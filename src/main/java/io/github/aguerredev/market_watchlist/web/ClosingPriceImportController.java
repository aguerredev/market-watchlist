package io.github.aguerredev.market_watchlist.web;

import java.text.NumberFormat;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;

import io.github.aguerredev.market_watchlist.quotes.eodhd.ClosingPriceImportService;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ImportListingCatalog;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ImportableListing;
import org.springframework.context.annotation.Profile;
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
@Profile("postgres & eodhd")
public class ClosingPriceImportController {

    private static final String IMPORT_PATH = "/imports";
    private static final String IMPORT_VIEW = "closing-price-import";
    private static final String SYMBOL_PARAMETER = "symbol";
    private static final String RETURN_TO_WATCHLIST = "returnToWatchlist";

    private final ImportListingCatalog catalog;
    private final ClosingPriceImportService service;

    public ClosingPriceImportController(
            ImportListingCatalog catalog, ClosingPriceImportService service) {
        this.catalog = catalog;
        this.service = service;
    }

    @GetMapping(IMPORT_PATH)
    public String showImportPage(
            @RequestParam(name = SYMBOL_PARAMETER, required = false) String symbol,
            Model model,
            Locale locale) {
        var listings = catalog.listings();
        var selectedListing = symbol == null ? listings.getFirst() : requireListing(symbol);

        var prices = service.savedPrices(selectedListing);
        model.addAttribute("listings", listings);
        model.addAttribute("selectedListing", selectedListing);
        model.addAttribute("savedPriceCount", prices.size());

        if (!prices.isEmpty()) {
            var latest = prices.getLast();
            var currency = selectedListing.currency();
            var priceFormat = NumberFormat.getCurrencyInstance(locale);
            priceFormat.setCurrency(currency);
            priceFormat.setMinimumFractionDigits(currency.getDefaultFractionDigits());
            priceFormat.setMaximumFractionDigits(currency.getDefaultFractionDigits());

            var dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                    .withLocale(locale);

            model.addAttribute("latestClose", priceFormat.format(latest.price()));
            model.addAttribute("latestDate", dateFormat.format(latest.date()));
        }

        var timeFormat = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
                .withLocale(locale)
                .withZone(ZoneOffset.UTC);

        service.lastSuccessfulImport(selectedListing).ifPresent(lastImport ->
                model.addAttribute("lastImport", timeFormat.format(lastImport)));

        return IMPORT_VIEW;
    }

    @PostMapping(IMPORT_PATH)
    public String importPrices(
            @RequestParam(SYMBOL_PARAMETER) String symbol,
            @RequestParam(ClosingPriceImportForm.FORM_TOKEN) String formToken,
            @RequestParam(name = RETURN_TO_WATCHLIST, defaultValue = "false") boolean returnToWatchlist,
            @SessionAttribute(name = ClosingPriceImportForm.SESSION_TOKEN, required = false) String sessionToken,
            RedirectAttributes redirectAttributes) {
        if (!formToken.equals(sessionToken)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }

        var listing = requireListing(symbol);
        var result = service.importPrices(listing);
        redirectAttributes.addAttribute(SYMBOL_PARAMETER, listing.providerSymbol());
        redirectAttributes.addFlashAttribute(
                "importStatus", result.name().toLowerCase(Locale.ROOT));

        return returnToWatchlist ? "redirect:/" : "redirect:" + IMPORT_PATH;
    }

    private ImportableListing requireListing(String providerSymbol) {
        return catalog.find(providerSymbol)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}