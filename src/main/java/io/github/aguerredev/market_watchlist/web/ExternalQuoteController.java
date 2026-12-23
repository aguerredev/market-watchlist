package io.github.aguerredev.market_watchlist.web;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet;
import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheetReader;
import io.github.aguerredev.market_watchlist.quotes.ExternalQuoteHistory;
import io.github.aguerredev.market_watchlist.quotes.ExternalQuoteReader;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ImportableListing;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class ExternalQuoteController {

    static final String PATH = "/quote-analysis";
    static final String RESUME_PATH = PATH + "/resume";
    static final String LISTING_PATH = PATH + "/listing";
    private static final String VIEW = "quote-analysis";
    private static final String REDIRECT = "redirect:" + PATH;
    private static final String QUOTE_ATTRIBUTE = "externalQuoteHistory";

    private final List<ExternalQuoteReader> readers;
    private final List<EtfFactsheetReader> factsheetReaders;
    private final SavedEtfQuotes savedQuotes;

    public ExternalQuoteController(List<ExternalQuoteReader> readers, List<EtfFactsheetReader> factsheetReaders,
            SavedEtfQuotes savedQuotes) {
        this.readers = List.copyOf(readers);
        this.factsheetReaders = List.copyOf(factsheetReaders);
        this.savedQuotes = savedQuotes;
    }

    @GetMapping(PATH)
    public String show(@SessionAttribute(name = QUOTE_ATTRIBUTE, required = false) QuoteResult result,
            Model model, Locale locale) {
        if (result != null) {
            var quote = result.history();
            model.addAttribute("quote", quote);
            if (result.savedListing() != null) {
                var listing = result.savedListing();
                model.addAttribute("savedSymbol", listing.providerSymbol());
                var alternatives = savedQuotes.listingsWithHistory(result.factsheet(), listing);
                if (alternatives.size() > 1) {
                    model.addAttribute("switchableListings", alternatives);
                }
            }
            model.addAttribute("currency", quote.currency().getCurrencyCode());
            PriceHistoryView.addHistory(model, quote.closes(), quote.currency(), locale, false);
            var periods = PriceHistoryView.periodPerformance(quote.closes(), locale);
            model.addAttribute("periodPerformance", periods);
            model.addAttribute("chartRanges", periods.stream().map(PriceHistoryView.PeriodPerformanceView::chartRange)
                    .toList());
        }
        return VIEW;
    }

    @GetMapping(RESUME_PATH)
    public String resume(@RequestParam String setup, @RequestParam String listing, HttpSession session,
            RedirectAttributes redirect) {
        var factsheet = QuoteSetup.require(session, setup).factsheet();
        session.removeAttribute(QUOTE_ATTRIBUTE);
        showSavedQuote(factsheet, listing, session, redirect);
        return REDIRECT;
    }

    @PostMapping(LISTING_PATH)
    public String switchListing(@RequestParam String url, @RequestParam String listing,
            @SessionAttribute(name = QUOTE_ATTRIBUTE, required = false) QuoteResult current,
            HttpSession session, RedirectAttributes redirect) {
        if (current == null || current.factsheet() == null || !current.history().source().toString().equals(url)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }

        var factsheet = current.factsheet();
        var result = savedQuotes.matchingListings(factsheet).stream()
                .filter(candidate -> candidate.providerSymbol().equals(listing))
                .findFirst()
                .flatMap(candidate -> savedQuotes.history(factsheet, candidate)
                        .map(history -> new QuoteResult(history, candidate, factsheet)));
        if (result.isPresent()) {
            session.setAttribute(QUOTE_ATTRIBUTE, result.orElseThrow());
        } else {
            redirect.addFlashAttribute("quoteError", "quote-analysis.saved-select-unavailable");
        }
        return REDIRECT;
    }

    @PostMapping(PATH)
    public String analyze(@RequestParam String url, @RequestParam(required = false) String listing,
            HttpSession session, RedirectAttributes redirect) {
        session.removeAttribute(QUOTE_ATTRIBUTE);
        var reader = readers.stream().filter(candidate -> candidate.supports(url)).findFirst();
        if (reader.isEmpty()) {
            analyzeSavedQuote(url, listing, session, redirect);
            return REDIRECT;
        }

        try {
            var quote = reader.orElseThrow().read(url);
            if (quote.isPresent()) {
                session.setAttribute(QUOTE_ATTRIBUTE, new QuoteResult(quote.orElseThrow(), null, null));
            } else {
                redirect.addFlashAttribute("quoteError", "quote-analysis.no-history");
            }
        } catch (IOException exception) {
            redirect.addFlashAttribute("quoteError", "quote-analysis.unavailable");
        }
        return REDIRECT;
    }

    private void analyzeSavedQuote(String url, String symbol, HttpSession session, RedirectAttributes redirect) {
        var reader = factsheetReaders.stream().filter(candidate -> candidate.supports(url)).findFirst();
        if (reader.isEmpty()) {
            redirect.addFlashAttribute("quoteError", "quote-analysis.unsupported");
            return;
        }

        try {
            var factsheet = session.getAttribute(EtfFactsheetController.FACTSHEET_ATTRIBUTE) instanceof EtfFactsheet current
                    && current.source().toString().equals(url) ? current : reader.orElseThrow().read(url);
            session.setAttribute(EtfFactsheetController.FACTSHEET_ATTRIBUTE, factsheet);
            showSavedQuote(factsheet, symbol, session, redirect);
        } catch (IOException exception) {
            redirect.addFlashAttribute("quoteError", "quote-analysis.unavailable");
            redirect.addFlashAttribute("factsheetSource", url);
        }
    }

    private void showSavedQuote(EtfFactsheet factsheet, String symbol, HttpSession session, RedirectAttributes redirect) {
        var choices = savedQuotes.matchingListings(factsheet);
        var selected = choices.stream()
                .filter(choice -> symbol == null ? choices.size() == 1 : choice.providerSymbol().equals(symbol))
                .findFirst();

        if (selected.isPresent()) {
            var listing = selected.orElseThrow();
            var history = savedQuotes.history(factsheet, listing);
            if (history.isPresent()) {
                session.setAttribute(QUOTE_ATTRIBUTE, new QuoteResult(history.orElseThrow(), listing, factsheet));
                return;
            }
            redirect.addFlashAttribute("quoteError", "quote-analysis.saved-no-closes");
            redirect.addFlashAttribute("listingToImport", listing.providerSymbol());
        } else if (choices.isEmpty()) {
            redirect.addFlashAttribute("quoteError", "quote-analysis.saved-no-listing");
            redirect.addFlashAttribute("missingListingIsin", factsheet.isin());
        }
        if (!choices.isEmpty()) {
            redirect.addFlashAttribute("savedListings", choices);
        }
        redirect.addFlashAttribute("factsheetSource", factsheet.source().toString());
        redirect.addFlashAttribute("quoteSetupToken", QuoteSetup.start(session, factsheet).token());
    }

    private record QuoteResult(ExternalQuoteHistory history, ImportableListing savedListing, EtfFactsheet factsheet) {}
}
