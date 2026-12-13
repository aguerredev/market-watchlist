package io.github.aguerredev.market_watchlist.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("assetName", "Global Equity ETF");
        model.addAttribute("ticker", "TEST");
        model.addAttribute("exchange", "Xetra");
        model.addAttribute("currency", "EUR");
        model.addAttribute("latestClose", "€102.50");
        model.addAttribute("dailyChange", "+2.50%");

        return "index";
    }
}
