package io.github.aguerredev.market_watchlist.web;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Currency;
import java.util.Locale;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    @GetMapping("/")
    public String home(Model model, Locale locale) {
        var tradingCurrency = Currency.getInstance("EUR");
        var priceFormat = NumberFormat.getCurrencyInstance(locale);
        priceFormat.setCurrency(tradingCurrency);

        var percentFormat = NumberFormat.getPercentInstance(locale);
        percentFormat.setMinimumFractionDigits(2);
        percentFormat.setMaximumFractionDigits(2);

        model.addAttribute("assetName", "Global Equity ETF");
        model.addAttribute("ticker", "DEMO");
        model.addAttribute("exchange", "Xetra");
        model.addAttribute("currency", tradingCurrency.getCurrencyCode());
        model.addAttribute("latestClose", priceFormat.format(new BigDecimal("102.50")));
        model.addAttribute("dailyChange", "+" + percentFormat.format(new BigDecimal("0.025")));

        return "index";
    }
}