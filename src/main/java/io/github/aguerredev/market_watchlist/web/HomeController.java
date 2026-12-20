package io.github.aguerredev.market_watchlist.web;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import io.github.aguerredev.market_watchlist.quotes.ClosingPrice;
import io.github.aguerredev.market_watchlist.quotes.DailyChange;
import io.github.aguerredev.market_watchlist.quotes.MovingAverage;
import io.github.aguerredev.market_watchlist.quotes.MovingAverageTrend;
import io.github.aguerredev.market_watchlist.quotes.PostgresClosingPriceRepository;
import io.github.aguerredev.market_watchlist.watchlist.SampleWatchlist;
import io.github.aguerredev.market_watchlist.watchlist.WatchlistEntry;
import io.github.aguerredev.market_watchlist.watchlist.WatchlistStore;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.SessionAttributes;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@SessionAttributes(HomeController.WATCHLIST_ATTRIBUTE)
public class HomeController {

    static final String WATCHLIST_ATTRIBUTE = "watchlist";

    private static final String DEFAULT_SYMBOL = "DEMO";
    private static final String SYMBOL_PARAMETER = "symbol";
    private static final String HOME_REDIRECT = "redirect:/";
    private static final String HOME_VIEW = "index";
    private static final String CHART_DATE_PATTERN = "d MMM";
    private static final int MOVING_AVERAGE_PERIOD = 3;
    private static final int MINIMUM_HISTORY_SIZE = MOVING_AVERAGE_PERIOD + 1;
    private static final int PERCENT_FRACTION_DIGITS = 2;

    private static final List<SampleQuote> SAMPLE_QUOTES = List.of(
            new SampleQuote(
                    "Global Equity ETF", DEFAULT_SYMBOL, "Xetra", Currency.getInstance("EUR"),
                    List.of(
                            new ClosingPrice(LocalDate.of(2026, 12, 7), new BigDecimal("98.50")),
                            new ClosingPrice(LocalDate.of(2026, 12, 8), new BigDecimal("99.75")),
                            new ClosingPrice(LocalDate.of(2026, 12, 9), new BigDecimal("99.25")),
                            new ClosingPrice(LocalDate.of(2026, 12, 10), new BigDecimal("100.00")),
                            new ClosingPrice(LocalDate.of(2026, 12, 11), new BigDecimal("102.50"))
                    )
            ),
            new SampleQuote(
                    "US Equity ETF", "DEMO2", "NYSE Arca", Currency.getInstance("USD"),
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

    public HomeController(
            Optional<WatchlistStore> postgresWatchlist,
            Optional<PostgresClosingPriceRepository> postgresClosingPrices) {
        this.postgresWatchlist = postgresWatchlist;
        this.postgresClosingPrices = postgresClosingPrices;
    }

    @ModelAttribute(WATCHLIST_ATTRIBUTE)
    public SampleWatchlist createWatchlist() {
        var initialEntries = SAMPLE_QUOTES.stream()
                .map(SampleQuote::entry)
                .toList();

        return new SampleWatchlist(initialEntries);
    }

    @GetMapping("/")
    public String home(
            @RequestParam(name = SYMBOL_PARAMETER, defaultValue = DEFAULT_SYMBOL) String symbol,
            @ModelAttribute(value = WATCHLIST_ATTRIBUTE, binding = false) SampleWatchlist sessionWatchlist,
            Model model,
            Locale locale) {
        var entries = postgresWatchlist.orElse(sessionWatchlist).entries();
        var watchedQuotes = SAMPLE_QUOTES.stream()
                .filter(quote -> entries.contains(quote.entry()))
                .toList();
        var availableQuotes = SAMPLE_QUOTES.stream()
                .filter(quote -> !entries.contains(quote.entry()))
                .toList();

        model.addAttribute("watchedQuotes", watchedQuotes);
        model.addAttribute("availableQuotes", availableQuotes);

        if (watchedQuotes.isEmpty()) {
            return HOME_VIEW;
        }

        var selectedQuote = watchedQuotes.stream()
                .filter(quote -> quote.getTicker().equals(symbol))
                .findFirst()
                .orElse(watchedQuotes.getFirst());

        var history = postgresClosingPrices
                .map(repository -> repository.findAll(
                        selectedQuote.getTicker(), selectedQuote.getExchange(), selectedQuote.currency()))
                .orElseGet(selectedQuote::history);

        if (history.size() < MINIMUM_HISTORY_SIZE) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Sample closing price history is incomplete");
        }

        var chartPrices = history.stream()
                .map(ClosingPrice::price)
                .toList();
        var previousPrices = chartPrices.subList(0, chartPrices.size() - 1);
        var latestClose = chartPrices.getLast();
        var dailyChange = DailyChange.calculate(previousPrices.getLast(), latestClose);

        var currentAverage = MovingAverage.calculate(chartPrices, MOVING_AVERAGE_PERIOD);
        var previousAverage = MovingAverage.calculate(previousPrices, MOVING_AVERAGE_PERIOD);

        var tradingCurrency = selectedQuote.currency();
        var priceDigits = tradingCurrency.getDefaultFractionDigits();
        var priceFormat = NumberFormat.getCurrencyInstance(locale);
        priceFormat.setCurrency(tradingCurrency);
        priceFormat.setMinimumFractionDigits(priceDigits);
        priceFormat.setMaximumFractionDigits(priceDigits);

        var displayedClose = latestClose.setScale(priceDigits, RoundingMode.HALF_EVEN);
        var displayedAverage = currentAverage.setScale(priceDigits, RoundingMode.HALF_EVEN);
        var displayedPreviousAverage = previousAverage.setScale(priceDigits, RoundingMode.HALF_EVEN);

        var trend = MovingAverageTrend.assess(
                displayedClose, displayedAverage, displayedPreviousAverage);

        var percentFormat = NumberFormat.getPercentInstance(locale);
        percentFormat.setMinimumFractionDigits(PERCENT_FRACTION_DIGITS);
        percentFormat.setMaximumFractionDigits(PERCENT_FRACTION_DIGITS);
        var changePrefix = dailyChange.signum() > 0 ? "+" : "";

        var dateFormat = DateTimeFormatter.ofPattern(CHART_DATE_PATTERN, locale);
        var chartLabels = history.stream()
                .map(close -> close.date().format(dateFormat))
                .toList();

        model.addAttribute("assetName", selectedQuote.name());
        model.addAttribute("ticker", selectedQuote.getTicker());
        model.addAttribute("exchange", selectedQuote.getExchange());
        model.addAttribute("currency", tradingCurrency.getCurrencyCode());
        model.addAttribute("latestClose", priceFormat.format(displayedClose));
        model.addAttribute("dailyChange", changePrefix + percentFormat.format(dailyChange));
        model.addAttribute("movingAverage", priceFormat.format(displayedAverage));
        model.addAttribute("previousMovingAverage", priceFormat.format(displayedPreviousAverage));
        model.addAttribute("movingAveragePeriod", MOVING_AVERAGE_PERIOD);
        model.addAttribute("movingAverageComparison", displayedClose.compareTo(displayedAverage));
        model.addAttribute("movingAverageTrendKey", switch (trend) {
            case BULLISH -> "home.moving-average-trend-bullish";
            case BEARISH -> "home.moving-average-trend-bearish";
            case MIXED -> "home.moving-average-trend-mixed";
            case NEUTRAL -> "home.moving-average-trend-neutral";
        });
        model.addAttribute("chartLabels", chartLabels);
        model.addAttribute("chartPrices", chartPrices);

        return HOME_VIEW;
    }

    @PostMapping("/watchlist/add")
    public String addQuote(
            @RequestParam(SYMBOL_PARAMETER) String symbol,
            @ModelAttribute(value = WATCHLIST_ATTRIBUTE, binding = false) SampleWatchlist sessionWatchlist,
            RedirectAttributes redirectAttributes) {
        var watchlist = postgresWatchlist.orElse(sessionWatchlist);

        findEntry(symbol).ifPresent(entry -> {
            watchlist.add(entry);
            redirectAttributes.addAttribute(SYMBOL_PARAMETER, entry.ticker());
        });

        return HOME_REDIRECT;
    }

    @PostMapping("/watchlist/remove")
    public String removeQuote(
            @RequestParam(SYMBOL_PARAMETER) String symbol,
            @ModelAttribute(value = WATCHLIST_ATTRIBUTE, binding = false) SampleWatchlist sessionWatchlist) {
        var watchlist = postgresWatchlist.orElse(sessionWatchlist);
        findEntry(symbol).ifPresent(watchlist::remove);

        return HOME_REDIRECT;
    }

    private Optional<WatchlistEntry> findEntry(String symbol) {
        return SAMPLE_QUOTES.stream()
                .filter(quote -> quote.getTicker().equals(symbol))
                .map(SampleQuote::entry)
                .findFirst();
    }

    private record SampleQuote(
            String name, String ticker, String exchange, Currency currency,
            List<ClosingPrice> history) {

        public String getTicker() {
            return ticker;
        }

        public String getExchange() {
            return exchange;
        }

        WatchlistEntry entry() {
            return new WatchlistEntry(ticker, exchange);
        }
    }
}