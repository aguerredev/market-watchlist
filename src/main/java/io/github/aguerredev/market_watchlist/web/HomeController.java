package io.github.aguerredev.market_watchlist.web;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Currency;
import java.util.Locale;

import io.github.aguerredev.market_watchlist.quotes.DailyChange;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    @GetMapping("/")
    public String home(Model model, Locale locale) {
        var previousClose = new BigDecimal("100.00");
        var latestClose = new BigDecimal("102.50");
        var dailyChange = DailyChange.calculate(previousClose, latestClose);

        var tradingCurrency = Currency.getInstance("EUR");
        var priceFormat = NumberFormat.getCurrencyInstance(locale);
        priceFormat.setCurrency(tradingCurrency);

        var percentFormat = NumberFormat.getPercentInstance(locale);
        percentFormat.setMinimumFractionDigits(2);
        percentFormat.setMaximumFractionDigits(2);
        var changePrefix = dailyChange.signum() > 0 ? "+" : "";

        model.addAttribute("assetName", "Global Equity ETF");
        model.addAttribute("ticker", "DEMO");
        model.addAttribute("exchange", "Xetra");
        model.addAttribute("currency", tradingCurrency.getCurrencyCode());
        model.addAttribute("latestClose", priceFormat.format(latestClose));
        model.addAttribute("dailyChange", changePrefix + percentFormat.format(dailyChange));

        return "index";
    }
}