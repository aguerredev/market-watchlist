package io.github.aguerredev.market_watchlist.web;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

import io.github.aguerredev.market_watchlist.quotes.ClosingPrice;
import io.github.aguerredev.market_watchlist.quotes.ClosingPriceRange;
import io.github.aguerredev.market_watchlist.quotes.DailyChange;
import io.github.aguerredev.market_watchlist.quotes.MovingAverage;
import io.github.aguerredev.market_watchlist.quotes.MovingAverageTrend;
import io.github.aguerredev.market_watchlist.quotes.PostgresClosingPriceRepository;
import io.github.aguerredev.market_watchlist.quotes.WeeklyMovingAverages;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ImportListingCatalog;
import io.github.aguerredev.market_watchlist.watchlist.SampleWatchlist;
import io.github.aguerredev.market_watchlist.watchlist.WatchlistEntry;
import io.github.aguerredev.market_watchlist.watchlist.WatchlistStore;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.SessionAttributes;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@SessionAttributes(HomeController.WATCHLIST_ATTRIBUTE)
public class HomeController {

    static final String WATCHLIST_ATTRIBUTE = "watchlist";

    private static final String DEFAULT_SYMBOL = "DEMO";
    private static final String SYMBOL_PARAMETER = "symbol";
    private static final String HOME_REDIRECT = "redirect:/";
    private static final String HOME_VIEW = "index";
    private static final List<ChartRange> CHART_RANGES = List.of(
            new ChartRange("1m", 1),
            new ChartRange("3m", 3),
            new ChartRange("1y", 12));
    private static final String DEFAULT_CHART_RANGE = "1y";
    private static final int DAILY_CHANGE_MINIMUM_CLOSES = 2;
    private static final int MOVING_AVERAGE_PERIOD = 3;
    private static final int TREND_MINIMUM_CLOSES = MOVING_AVERAGE_PERIOD + 1;
    private static final int PERCENT_FRACTION_DIGITS = 2;
    private static final RoundingMode PRICE_ROUNDING = RoundingMode.HALF_EVEN;

    private static final List<Listing> SAMPLE_LISTINGS = List.of(
            new Listing(
                    DEFAULT_SYMBOL, "Global Equity ETF", DEFAULT_SYMBOL, "Xetra",
                    Currency.getInstance("EUR"),
                    List.of(
                            new ClosingPrice(LocalDate.of(2026, 12, 7), new BigDecimal("98.50")),
                            new ClosingPrice(LocalDate.of(2026, 12, 8), new BigDecimal("99.75")),
                            new ClosingPrice(LocalDate.of(2026, 12, 9), new BigDecimal("99.25")),
                            new ClosingPrice(LocalDate.of(2026, 12, 10), new BigDecimal("100.00")),
                            new ClosingPrice(LocalDate.of(2026, 12, 11), new BigDecimal("102.50"))
                    )
            ),
            new Listing(
                    "DEMO2", "US Equity ETF", "DEMO2", "NYSE Arca",
                    Currency.getInstance("USD"),
                    List.of(
                            new ClosingPrice(LocalDate.of(2026, 12, 7), new BigDecimal("51.00")),
                            new ClosingPrice(LocalDate.of(2026, 12, 8), new BigDecimal("50.75")),
                            new ClosingPrice(LocalDate.of(2026, 12, 9), new BigDecimal("50.50")),
                            new ClosingPrice(LocalDate.of(2026, 12, 10), new BigDecimal("50.00")),
                            new ClosingPrice(LocalDate.of(2026, 12, 11), new BigDecimal("49.00"))
                    )
            )
    );

    private final Optional<WatchlistStore> postgresWatchlist;
    private final Optional<PostgresClosingPriceRepository> postgresClosingPrices;
    private final Optional<ImportListingCatalog> importCatalog;

    public HomeController(
            Optional<WatchlistStore> postgresWatchlist,
            Optional<PostgresClosingPriceRepository> postgresClosingPrices,
            Optional<ImportListingCatalog> importCatalog) {
        this.postgresWatchlist = postgresWatchlist;
        this.postgresClosingPrices = postgresClosingPrices;
        this.importCatalog = importCatalog;
    }

    private List<Listing> listings() {
        var demoListings = postgresWatchlist.isEmpty() ? SAMPLE_LISTINGS.stream() : Stream.<Listing>empty();
        return Stream.concat(
                        demoListings,
                        importCatalog.stream()
                                .flatMap(catalog -> catalog.listings().stream())
                                .map(listing -> new Listing(
                                        listing.providerSymbol(), listing.name(), listing.ticker(),
                                        listing.exchange(), listing.currency(), List.of())))
                .toList();
    }

    @ModelAttribute(WATCHLIST_ATTRIBUTE)
    public SampleWatchlist createWatchlist() {
        var entries = postgresWatchlist.isEmpty()
                ? SAMPLE_LISTINGS.stream().map(Listing::entry).toList()
                : List.<WatchlistEntry>of();
        return new SampleWatchlist(entries);
    }

    @GetMapping("/")
    public String home(
            @RequestParam(name = SYMBOL_PARAMETER, defaultValue = DEFAULT_SYMBOL) String symbol,
            @ModelAttribute(value = WATCHLIST_ATTRIBUTE, binding = false) SampleWatchlist sessionWatchlist,
            Model model,
            Locale locale) {
        var entries = postgresWatchlist.orElse(sessionWatchlist).entries();
        var availableListings = listings();
        var watchedQuotes = availableListings.stream()
                .filter(listing -> entries.contains(listing.entry()))
                .toList();
        var availableQuotes = availableListings.stream()
                .filter(listing -> !entries.contains(listing.entry()))
                .toList();

        model.addAttribute("watchedQuotes", watchedQuotes);
        model.addAttribute("availableQuotes", availableQuotes);

        if (watchedQuotes.isEmpty()) {
            return HOME_VIEW;
        }

        var selected = watchedQuotes.stream()
                .filter(listing -> listing.symbol().equals(symbol))
                .findFirst()
                .orElse(watchedQuotes.getFirst());

        model.addAttribute("assetName", selected.name());
        model.addAttribute("selectedSymbol", selected.symbol());
        model.addAttribute("ticker", selected.ticker());
        model.addAttribute("exchange", selected.exchange());
        model.addAttribute("currency", selected.currency().getCurrencyCode());
        var sampleData = !selected.sampleHistory().isEmpty();
        model.addAttribute("sampleData", sampleData);

        var history = postgresClosingPrices
                .map(repository -> repository.findAll(
                        selected.ticker(), selected.exchange(), selected.currency()))
                .orElseGet(selected::sampleHistory);

        if (!history.isEmpty()) {
            addHistory(model, history, selected.currency(), locale, sampleData);
        }

        return HOME_VIEW;
    }

    @PostMapping("/watchlist/add")
    public String addQuote(
            @RequestParam(SYMBOL_PARAMETER) String symbol,
            @ModelAttribute(value = WATCHLIST_ATTRIBUTE, binding = false) SampleWatchlist sessionWatchlist,
            RedirectAttributes redirectAttributes) {
        var watchlist = postgresWatchlist.orElse(sessionWatchlist);

        findListing(symbol).ifPresent(listing -> {
            watchlist.add(listing.entry());
            redirectAttributes.addAttribute(SYMBOL_PARAMETER, listing.symbol());
        });

        return HOME_REDIRECT;
    }

    @PostMapping("/watchlist/remove")
    public String removeQuote(
            @RequestParam(SYMBOL_PARAMETER) String symbol,
            @ModelAttribute(value = WATCHLIST_ATTRIBUTE, binding = false) SampleWatchlist sessionWatchlist) {
        var watchlist = postgresWatchlist.orElse(sessionWatchlist);
        findListing(symbol).map(Listing::entry).ifPresent(watchlist::remove);

        return HOME_REDIRECT;
    }

    private Optional<Listing> findListing(String symbol) {
        return listings().stream()
                .filter(listing -> listing.symbol().equals(symbol))
                .findFirst();
    }

    private void addHistory(
            Model model, List<ClosingPrice> history, Currency currency, Locale locale,
            boolean sampleData) {
        var prices = history.stream().map(ClosingPrice::price).toList();
        var latest = history.getLast();
        var priceDigits = currency.getDefaultFractionDigits();
        var displayedClose = latest.price().setScale(priceDigits, PRICE_ROUNDING);

        var priceFormat = NumberFormat.getCurrencyInstance(locale);
        priceFormat.setCurrency(currency);
        priceFormat.setMinimumFractionDigits(priceDigits);
        priceFormat.setMaximumFractionDigits(priceDigits);

        var dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withLocale(locale);

        model.addAttribute("latestClose", priceFormat.format(displayedClose));
        model.addAttribute("latestDate", dateFormat.format(latest.date()));
        model.addAttribute("chartLabels", history.stream()
                .map(close -> dateFormat.format(close.date()))
                .toList());
        model.addAttribute("chartPrices", prices);
        model.addAttribute("chartRanges", CHART_RANGES.stream()
                .map(range -> chartRangeView(range, history, latest.date()))
                .toList());

        var percentFormat = NumberFormat.getPercentInstance(locale);
        percentFormat.setMinimumFractionDigits(PERCENT_FRACTION_DIGITS);
        percentFormat.setMaximumFractionDigits(PERCENT_FRACTION_DIGITS);

        var range = ClosingPriceRange.fromChronologicalHistory(history);
        model.addAttribute("closingRange", new ClosingRangeView(
                priceFormat.format(range.low()), priceFormat.format(range.high()),
                dateFormat.format(range.firstCloseDate()), dateFormat.format(range.lastCloseDate()),
                range.partialHistory(), range.position().orElse(null),
                range.position().map(percentFormat::format).orElse(null)));

        if (prices.size() >= DAILY_CHANGE_MINIMUM_CLOSES) {
            var previousClose = prices.get(prices.size() - DAILY_CHANGE_MINIMUM_CLOSES);
            var change = DailyChange.calculate(previousClose, latest.price());
            model.addAttribute("dailyChange", formatSignedPercent(change, percentFormat));
            model.addAttribute("dailyChangeDirection", change.signum());
        }

        if (prices.size() >= MOVING_AVERAGE_PERIOD) {
            addMovingAverage(model, prices, displayedClose, priceFormat, priceDigits);
        }

        if (!sampleData) {
            var today = LocalDate.now(ZoneOffset.UTC);
            var readings = WeeklyMovingAverages.calculate(history, today);
            model.addAttribute("chartOverlays", WeeklyMovingAverages.chartOverlays(history, today));
            readings.getFirst().lastCloseDate().ifPresent(date ->
                    model.addAttribute("weeklyThrough", dateFormat.format(date)));
            model.addAttribute("weeklyAverages", readings.stream()
                    .map(reading -> weeklyView(reading, latest.price(), displayedClose,
                            priceFormat, percentFormat, priceDigits))
                    .toList());
        }
    }

    private WeeklyAverageView weeklyView(
            WeeklyMovingAverages.Reading reading, BigDecimal latestClose, BigDecimal displayedClose,
            NumberFormat priceFormat, NumberFormat percentFormat, int priceDigits) {
        if (reading.current().isEmpty()) {
            return new WeeklyAverageView(reading.period(), reading.availableWeeks(), null, null, null);
        }

        var average = reading.current().orElseThrow();
        var displayedAverage = average.setScale(priceDigits, PRICE_ROUNDING);
        var distance = DailyChange.calculate(average, latestClose);
        var trendKey = reading.previous()
                .map(previous -> previous.setScale(priceDigits, PRICE_ROUNDING))
                .map(previous -> MovingAverageTrend.assess(displayedClose, displayedAverage, previous))
                .map(trend -> "home.weekly-trend-" + trend.name().toLowerCase(Locale.ROOT))
                .orElse(null);

        return new WeeklyAverageView(reading.period(), reading.availableWeeks(),
                priceFormat.format(displayedAverage), formatSignedPercent(distance, percentFormat),
                trendKey);
    }

    private static String formatSignedPercent(BigDecimal change, NumberFormat format) {
        var prefix = change.signum() > 0 ? "+" : "";
        return prefix + format.format(change);
    }

    private void addMovingAverage(
            Model model, List<BigDecimal> prices, BigDecimal displayedClose,
            NumberFormat priceFormat, int priceDigits) {
        var currentAverage = MovingAverage.calculate(prices, MOVING_AVERAGE_PERIOD)
                .setScale(priceDigits, PRICE_ROUNDING);

        model.addAttribute("movingAverage", priceFormat.format(currentAverage));
        model.addAttribute("movingAveragePeriod", MOVING_AVERAGE_PERIOD);
        model.addAttribute("movingAverageComparison", displayedClose.compareTo(currentAverage));

        if (prices.size() >= TREND_MINIMUM_CLOSES) {
            var previousPrices = prices.subList(0, prices.size() - 1);
            var previousAverage = MovingAverage.calculate(previousPrices, MOVING_AVERAGE_PERIOD)
                    .setScale(priceDigits, PRICE_ROUNDING);
            var trend = MovingAverageTrend.assess(displayedClose, currentAverage, previousAverage);

            model.addAttribute("previousMovingAverage", priceFormat.format(previousAverage));
            model.addAttribute("movingAverageTrendKey", switch (trend) {
                case BULLISH -> "home.moving-average-trend-bullish";
                case BEARISH -> "home.moving-average-trend-bearish";
                case MIXED -> "home.moving-average-trend-mixed";
                case NEUTRAL -> "home.moving-average-trend-neutral";
            });
        }
    }

    private static ChartRangeView chartRangeView(
            ChartRange range, List<ClosingPrice> history, LocalDate latestDate) {
        var cutoff = latestDate.minusMonths(range.months());
        var startIndex = Math.toIntExact(history.stream()
                .takeWhile(close -> close.date().isBefore(cutoff))
                .count());
        return new ChartRangeView(range.key(), startIndex, DEFAULT_CHART_RANGE.equals(range.key()));
    }

    private record ChartRange(String key, int months) {
    }

    public record ChartRangeView(String key, int startIndex, boolean selected) {
    }

    public record ClosingRangeView(
            String low, String high, String firstCloseDate, String lastCloseDate,
            boolean partialHistory, BigDecimal position, String formattedPosition) {
    }

    public record WeeklyAverageView(
            int period, int availableWeeks, String average, String distance, String trendKey) {
    }

    public record Listing(
            String symbol, String name, String ticker, String exchange,
            Currency currency, List<ClosingPrice> sampleHistory) {

        WatchlistEntry entry() {
            return new WatchlistEntry(ticker, exchange);
        }
    }
}