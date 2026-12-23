package io.github.aguerredev.market_watchlist.web;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import io.github.aguerredev.market_watchlist.quotes.eodhd.EodhdEtfSearchClient;
import io.github.aguerredev.market_watchlist.quotes.eodhd.EodhdRequestBudget;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ImportListingCatalog;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ImportableListing;
import jakarta.servlet.http.HttpSession;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@Profile("postgres & eodhd")
public class EtfSearchController {

    static final String SEARCH_PATH = "/etfs/search";
    private static final String ADD_PATH = "/etfs/add";
    private static final String SEARCH_REDIRECT = "redirect:" + SEARCH_PATH;
    private static final String SEARCH_ATTRIBUTE = "etfSearchResults";
    private static final String TOKEN_ATTRIBUTE = "etfSearchFormToken";
    private static final int MAX_QUERY_LENGTH = 100;

    private final EodhdEtfSearchClient client;
    private final EodhdRequestBudget budget;
    private final ImportListingCatalog catalog;
    private final Clock clock;

    public EtfSearchController(EodhdEtfSearchClient client, EodhdRequestBudget budget,
            ImportListingCatalog catalog, Clock clock) {
        this.client = client;
        this.budget = budget;
        this.catalog = catalog;
        this.clock = clock;
    }

    @GetMapping(SEARCH_PATH)
    public String showSearch(@RequestParam(name = "query", required = false) String query,
            @RequestParam(required = false) String setup, HttpSession session, Model model) {
        var quoteSetup = setup == null ? null : QuoteSetup.require(session, setup);
        var token = session.getAttribute(TOKEN_ATTRIBUTE);
        if (token == null) {
            token = UUID.randomUUID().toString();
            session.setAttribute(TOKEN_ATTRIBUTE, token);
        }

        model.addAttribute("formToken", token);
        if (quoteSetup != null) {
            model.addAttribute("quoteSetupToken", quoteSetup.token());
        }
        var prefill = query == null ? (quoteSetup == null ? "" : quoteSetup.factsheet().isin()) : query.strip();
        var hasPrefill = !prefill.isEmpty() && prefill.length() <= MAX_QUERY_LENGTH;
        if (hasPrefill) {
            model.addAttribute("query", prefill);
            model.addAttribute("searchPrefill", prefill);
        }
        if (session.getAttribute(SEARCH_ATTRIBUTE) instanceof SearchResults results
                && (!hasPrefill || results.query().equalsIgnoreCase(prefill))) {
            model.addAttribute("query", results.query());
            model.addAttribute("results", results.listings().stream()
                    .filter(listing -> quoteSetup == null || SavedEtfQuotes.matches(quoteSetup.factsheet(), listing))
                    .toList());
        }

        return "etf-search";
    }

    @PostMapping(SEARCH_PATH)
    public String search(@RequestParam String query, @RequestParam String formToken,
            @RequestParam(required = false) String setup, HttpSession session, RedirectAttributes redirect) {
        requireFormToken(formToken, session);
        if (setup != null) {
            redirect.addAttribute("setup", QuoteSetup.require(session, setup).token());
        }
        var term = query.strip();

        if (term.isEmpty() || term.length() > MAX_QUERY_LENGTH) {
            redirect.addFlashAttribute("searchStatus", "invalid");
            return SEARCH_REDIRECT;
        }

        if (setup != null) {
            redirect.addAttribute("query", term);
        }

        if (session.getAttribute(SEARCH_ATTRIBUTE) instanceof SearchResults previous
                && previous.query().equalsIgnoreCase(term)) {
            return SEARCH_REDIRECT;
        }

        session.removeAttribute(SEARCH_ATTRIBUTE);
        if (!budget.tryAcquire(LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC))) {
            redirect.addFlashAttribute("searchStatus", "limit");
            return SEARCH_REDIRECT;
        }

        try {
            session.setAttribute(SEARCH_ATTRIBUTE, new SearchResults(term, client.search(term)));
        } catch (IllegalStateException exception) {
            redirect.addFlashAttribute("searchStatus", "unavailable");
        }

        return SEARCH_REDIRECT;
    }

    @PostMapping(ADD_PATH)
    public String add(@RequestParam String symbol, @RequestParam String formToken,
            @RequestParam(required = false) String setup, HttpSession session, RedirectAttributes redirect) {
        requireFormToken(formToken, session);
        var quoteSetup = setup == null ? null : QuoteSetup.require(session, setup);

        if (!(session.getAttribute(SEARCH_ATTRIBUTE) instanceof SearchResults results)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }

        var listing = results.listings().stream()
                .filter(result -> result.providerSymbol().equals(symbol))
                .filter(result -> quoteSetup == null || SavedEtfQuotes.matches(quoteSetup.factsheet(), result))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        catalog.registerAndFollow(listing);
        redirect.addAttribute("symbol", listing.providerSymbol());
        if (quoteSetup != null) {
            redirect.addAttribute("setup", quoteSetup.token());
            return "redirect:" + ClosingPriceImportController.IMPORT_PATH;
        }
        return "redirect:/";
    }

    private void requireFormToken(String formToken, HttpSession session) {
        if (!formToken.equals(session.getAttribute(TOKEN_ATTRIBUTE))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    private record SearchResults(String query, List<ImportableListing> listings) {
    }
}
