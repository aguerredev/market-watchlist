package io.github.aguerredev.market_watchlist.web;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

import io.github.aguerredev.market_watchlist.quotes.ExternalQuoteHistory;
import io.github.aguerredev.market_watchlist.quotes.ExternalQuoteReader;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class ExternalQuoteController {

    static final String PATH = "/quote-analysis";
    private static final String VIEW = "quote-analysis";
    private static final String REDIRECT = "redirect:" + PATH;
    private static final String QUOTE_ATTRIBUTE = "externalQuoteHistory";

    private final List<ExternalQuoteReader> readers;

    public ExternalQuoteController(List<ExternalQuoteReader> readers) {
        this.readers = List.copyOf(readers);
    }

    @GetMapping(PATH)
    public String show(@SessionAttribute(name = QUOTE_ATTRIBUTE, required = false) ExternalQuoteHistory quote,
            Model model, Locale locale) {
        if (quote != null) {
            model.addAttribute("quote", quote);
            model.addAttribute("currency", quote.currency().getCurrencyCode());
            PriceHistoryView.addHistory(model, quote.closes(), quote.currency(), locale, false);
            var periods = PriceHistoryView.periodPerformance(quote.closes(), locale);
            model.addAttribute("periodPerformance", periods);
            model.addAttribute("chartRanges", periods.stream().map(PriceHistoryView.PeriodPerformanceView::chartRange)
                    .toList());
        }
        return VIEW;
    }

    @PostMapping(PATH)
    public String analyze(@RequestParam String url, HttpSession session, RedirectAttributes redirect) {
        session.removeAttribute(QUOTE_ATTRIBUTE);
        var reader = readers.stream().filter(candidate -> candidate.supports(url)).findFirst();
        if (reader.isEmpty()) {
            redirect.addFlashAttribute("quoteError", "quote-analysis.unsupported");
            return REDIRECT;
        }

        try {
            var quote = reader.orElseThrow().read(url);
            if (quote.isPresent()) {
                session.setAttribute(QUOTE_ATTRIBUTE, quote.orElseThrow());
            } else {
                redirect.addFlashAttribute("quoteError", "quote-analysis.no-history");
            }
        } catch (IOException exception) {
            redirect.addFlashAttribute("quoteError", "quote-analysis.unavailable");
        }
        return REDIRECT;
    }
}
