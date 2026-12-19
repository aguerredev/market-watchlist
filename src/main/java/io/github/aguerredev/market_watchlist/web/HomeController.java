package io.github.aguerredev.market_watchlist.web;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Currency;
import java.util.List;
import java.util.Locale;

import io.github.aguerredev.market_watchlist.quotes.DailyChange;
import io.github.aguerredev.market_watchlist.quotes.MovingAverage;
import io.github.aguerredev.market_watchlist.quotes.MovingAverageTrend;
import io.github.aguerredev.market_watchlist.watchlist.SampleWatchlist;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.SessionAttributes;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@SessionAttributes("watchlist")
public class HomeController {

    private static final String DEFAULT_SYMBOL = "DEMO";
    private static final int MOVING_AVERAGE_PERIOD = 3;
    private static final int PERCENT_FRACTION_DIGITS = 2;
    private static final String CHART_DATE_PATTERN = "d MMM";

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

    @ModelAttribute("watchlist")
    public SampleWatchlist createWatchlist() {
        var initialSymbols = SAMPLE_QUOTES.stream()
                .map(SampleQuote::getTicker)
                .toList();

        return new SampleWatchlist(initialSymbols);
    }

    @GetMapping("/")
    public String home(
            @RequestParam(name = "symbol", defaultValue = DEFAULT_SYMBOL) String symbol,
            @ModelAttribute(value = "watchlist", binding = false) SampleWatchlist watchlist,
            Model model,
            Locale locale) {
        var watchedSymbols = watchlist.symbols();
        var watchedQuotes = SAMPLE_QUOTES.stream()
                .filter(quote -> watchedSymbols.contains(quote.getTicker()))
                .toList();
        var availableQuotes = SAMPLE_QUOTES.stream()
                .filter(quote -> !watchedSymbols.contains(quote.getTicker()))
                .toList();

        model.addAttribute("watchedQuotes", watchedQuotes);
        model.addAttribute("availableQuotes", availableQuotes);

        if (watchedQuotes.isEmpty()) {
            return "index";
        }

        var selectedQuote = watchedQuotes.stream()
                .filter(quote -> quote.getTicker().equals(symbol))
                .findFirst()
                .orElse(watchedQuotes.getFirst());

        var chartPrices = selectedQuote.history().stream()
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
        var chartLabels = selectedQuote.history().stream()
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

        return "index";
    }

    @PostMapping("/watchlist/add")
    public String addQuote(
            @RequestParam("symbol") String symbol,
            @ModelAttribute(value = "watchlist", binding = false) SampleWatchlist watchlist,
            RedirectAttributes redirectAttributes) {
        var isKnownSymbol = SAMPLE_QUOTES.stream()
                .anyMatch(quote -> quote.getTicker().equals(symbol));

        if (isKnownSymbol) {
            watchlist.add(symbol);
            redirectAttributes.addAttribute("symbol", symbol);
        }

        return "redirect:/";
    }

    @PostMapping("/watchlist/remove")
    public String removeQuote(
            @RequestParam("symbol") String symbol,
            @ModelAttribute(value = "watchlist", binding = false) SampleWatchlist watchlist) {
        watchlist.remove(symbol);
        return "redirect:/";
    }

    private record ClosingPrice(LocalDate date, BigDecimal price) {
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
    }
}