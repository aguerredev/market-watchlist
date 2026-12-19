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
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    private static final String SAMPLE_ASSET_NAME = "Global Equity ETF";
    private static final String SAMPLE_TICKER = "DEMO";
    private static final String SAMPLE_EXCHANGE = "Xetra";
    private static final Currency SAMPLE_CURRENCY = Currency.getInstance("EUR");

    private static final int MOVING_AVERAGE_PERIOD = 3;
    private static final int PERCENT_FRACTION_DIGITS = 2;
    private static final String CHART_DATE_PATTERN = "d MMM";

    private static final List<ClosingPrice> SAMPLE_HISTORY = List.of(
            new ClosingPrice(LocalDate.of(2026, 12, 7), new BigDecimal("98.50")),
            new ClosingPrice(LocalDate.of(2026, 12, 8), new BigDecimal("99.75")),
            new ClosingPrice(LocalDate.of(2026, 12, 9), new BigDecimal("99.25")),
            new ClosingPrice(LocalDate.of(2026, 12, 10), new BigDecimal("100.00")),
            new ClosingPrice(LocalDate.of(2026, 12, 11), new BigDecimal("102.50"))
    );

    @GetMapping("/")
    public String home(Model model, Locale locale) {
        var chartPrices = SAMPLE_HISTORY.stream()
                .map(ClosingPrice::price)
                .toList();
        var previousPrices = chartPrices.subList(0, chartPrices.size() - 1);
        var latestClose = chartPrices.getLast();
        var dailyChange = DailyChange.calculate(previousPrices.getLast(), latestClose);

        var currentAverage = MovingAverage.calculate(chartPrices, MOVING_AVERAGE_PERIOD);
        var previousAverage = MovingAverage.calculate(previousPrices, MOVING_AVERAGE_PERIOD);

        var priceDigits = SAMPLE_CURRENCY.getDefaultFractionDigits();
        var priceFormat = NumberFormat.getCurrencyInstance(locale);
        priceFormat.setCurrency(SAMPLE_CURRENCY);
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
        var chartLabels = SAMPLE_HISTORY.stream()
                .map(close -> close.date().format(dateFormat))
                .toList();

        model.addAttribute("assetName", SAMPLE_ASSET_NAME);
        model.addAttribute("ticker", SAMPLE_TICKER);
        model.addAttribute("exchange", SAMPLE_EXCHANGE);
        model.addAttribute("currency", SAMPLE_CURRENCY.getCurrencyCode());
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

    private record ClosingPrice(LocalDate date, BigDecimal price) {
    }
}