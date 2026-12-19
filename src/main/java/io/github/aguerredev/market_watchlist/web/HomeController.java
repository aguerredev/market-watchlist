package io.github.aguerredev.market_watchlist.web;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Currency;
import java.util.List;
import java.util.Locale;

import io.github.aguerredev.market_watchlist.quotes.DailyChange;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    private static final List<ClosingPrice> SAMPLE_HISTORY = List.of(
            new ClosingPrice(LocalDate.of(2026, 12, 7), new BigDecimal("98.50")),
            new ClosingPrice(LocalDate.of(2026, 12, 8), new BigDecimal("99.75")),
            new ClosingPrice(LocalDate.of(2026, 12, 9), new BigDecimal("99.25")),
            new ClosingPrice(LocalDate.of(2026, 12, 10), new BigDecimal("100.00")),
            new ClosingPrice(LocalDate.of(2026, 12, 11), new BigDecimal("102.50"))
    );

    @GetMapping("/")
    public String home(Model model, Locale locale) {
        var previousClose = SAMPLE_HISTORY.get(SAMPLE_HISTORY.size() - 2).price();
        var latestClose = SAMPLE_HISTORY.getLast().price();
        var dailyChange = DailyChange.calculate(previousClose, latestClose);

        var tradingCurrency = Currency.getInstance("EUR");
        var priceFormat = NumberFormat.getCurrencyInstance(locale);
        priceFormat.setCurrency(tradingCurrency);

        var percentFormat = NumberFormat.getPercentInstance(locale);
        percentFormat.setMinimumFractionDigits(2);
        percentFormat.setMaximumFractionDigits(2);
        var changePrefix = dailyChange.signum() > 0 ? "+" : "";

        var dateFormat = DateTimeFormatter.ofPattern("d MMM", locale);
        var chartLabels = SAMPLE_HISTORY.stream()
                .map(close -> close.date().format(dateFormat))
                .toList();
        var chartPrices = SAMPLE_HISTORY.stream()
                .map(ClosingPrice::price)
                .toList();

        model.addAttribute("assetName", "Global Equity ETF");
        model.addAttribute("ticker", "DEMO");
        model.addAttribute("exchange", "Xetra");
        model.addAttribute("currency", tradingCurrency.getCurrencyCode());
        model.addAttribute("latestClose", priceFormat.format(latestClose));
        model.addAttribute("dailyChange", changePrefix + percentFormat.format(dailyChange));
        model.addAttribute("chartLabels", chartLabels);
        model.addAttribute("chartPrices", chartPrices);

        return "index";
    }

    private record ClosingPrice(LocalDate date, BigDecimal price) {
    }
}