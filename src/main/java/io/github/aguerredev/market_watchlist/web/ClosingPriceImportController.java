package io.github.aguerredev.market_watchlist.web;

import java.text.NumberFormat;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;
import java.util.UUID;

import io.github.aguerredev.market_watchlist.quotes.eodhd.ClosingPriceImportService;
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
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@Profile("postgres & eodhd")
public class ClosingPriceImportController {

    private static final String IMPORT_PATH = "/imports";
    private static final String IMPORT_VIEW = "closing-price-import";
    private static final String SYMBOL_PARAMETER = "symbol";
    private static final String FORM_TOKEN_PARAMETER = "formToken";
    private static final String FORM_TOKEN_ATTRIBUTE = "closingPriceImportFormToken";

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
            HttpSession session,
            Model model,
            Locale locale) {
        var listings = catalog.listings();
        var selectedListing = symbol == null ? listings.getFirst() : requireListing(symbol);

        var formToken = session.getAttribute(FORM_TOKEN_ATTRIBUTE);
        if (formToken == null) {
            formToken = UUID.randomUUID().toString();
            session.setAttribute(FORM_TOKEN_ATTRIBUTE, formToken);
        }

        var prices = service.savedPrices(selectedListing);
        model.addAttribute("formToken", formToken);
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
            @RequestParam(FORM_TOKEN_PARAMETER) String formToken,
            @SessionAttribute(name = FORM_TOKEN_ATTRIBUTE, required = false) String sessionToken,
            RedirectAttributes redirectAttributes) {
        if (!formToken.equals(sessionToken)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }

        var listing = requireListing(symbol);
        var result = service.importPrices(listing);
        redirectAttributes.addAttribute(SYMBOL_PARAMETER, listing.providerSymbol());
        redirectAttributes.addFlashAttribute(
                "importStatus", result.name().toLowerCase(Locale.ROOT));

        return "redirect:" + IMPORT_PATH;
    }

    private ImportableListing requireListing(String providerSymbol) {
        return catalog.find(providerSymbol)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}