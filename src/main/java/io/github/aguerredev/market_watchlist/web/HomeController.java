package io.github.aguerredev.market_watchlist.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

import io.github.aguerredev.market_watchlist.quotes.ClosingPrice;
import io.github.aguerredev.market_watchlist.quotes.PostgresClosingPriceRepository;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ImportListingCatalog;
import io.github.aguerredev.market_watchlist.watchlist.SampleWatchlist;
import io.github.aguerredev.market_watchlist.watchlist.WatchlistEntry;
import io.github.aguerredev.market_watchlist.watchlist.WatchlistStore;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.SessionAttributes;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@SessionAttributes(HomeController.WATCHLIST_ATTRIBUTE)
public class HomeController {

    static final String WATCHLIST_ATTRIBUTE = "watchlist";

    private static final String DEFAULT_SYMBOL = "DEMO";
    private static final String SYMBOL_PARAMETER = "symbol";
    private static final String HOME_REDIRECT = "redirect:/";
    private static final String HOME_VIEW = "index";
    private static final List<Listing> SAMPLE_LISTINGS = List.of(
            new Listing(
                    DEFAULT_SYMBOL, "Global Equity ETF", DEFAULT_SYMBOL, "Xetra",
                    Currency.getInstance("EUR"),
                    List.of(
                            new ClosingPrice(LocalDate.of(2026, 12, 7), new BigDecimal("98.50")),
                            new ClosingPrice(LocalDate.of(2026, 12, 8), new BigDecimal("99.75")),
                            new ClosingPrice(LocalDate.of(2026, 12, 9), new BigDecimal("99.25")),
                            new ClosingPrice(LocalDate.of(2026, 12, 10), new BigDecimal("100.00")),
                            new ClosingPrice(LocalDate.of(2026, 12, 11), new BigDecimal("102.50"))
                    )
            ),
            new Listing(
                    "DEMO2", "US Equity ETF", "DEMO2", "NYSE Arca",
                    Currency.getInstance("USD"),
                    List.of(
                            new ClosingPrice(LocalDate.of(2026, 12, 7), new BigDecimal("51.00")),
                            new ClosingPrice(LocalDate.of(2026, 12, 8), new BigDecimal("50.75")),
                            new ClosingPrice(LocalDate.of(2026, 12, 9), new BigDecimal("50.50")),
                            new ClosingPrice(LocalDate.of(2026, 12, 10), new BigDecimal("50.00")),
                            new ClosingPrice(LocalDate.of(2026, 12, 11), new BigDecimal("49.00"))
                    )
            )
    );

    private final Optional<WatchlistStore> postgresWatchlist;
    private final Optional<PostgresClosingPriceRepository> postgresClosingPrices;
    private final Optional<ImportListingCatalog> importCatalog;

    public HomeController(
            Optional<WatchlistStore> postgresWatchlist,
            Optional<PostgresClosingPriceRepository> postgresClosingPrices,
            Optional<ImportListingCatalog> importCatalog) {
        this.postgresWatchlist = postgresWatchlist;
        this.postgresClosingPrices = postgresClosingPrices;
        this.importCatalog = importCatalog;
    }

    private List<Listing> listings() {
        var demoListings = postgresWatchlist.isEmpty() ? SAMPLE_LISTINGS.stream() : Stream.<Listing>empty();
        return Stream.concat(
                        demoListings,
                        importCatalog.stream()
                                .flatMap(catalog -> catalog.listings().stream())
                                .map(listing -> new Listing(
                                        listing.providerSymbol(), listing.name(), listing.ticker(),
                                        listing.exchange(), listing.currency(), List.of())))
                .toList();
    }

    @ModelAttribute(WATCHLIST_ATTRIBUTE)
    public SampleWatchlist createWatchlist() {
        var entries = postgresWatchlist.isEmpty()
                ? SAMPLE_LISTINGS.stream().map(Listing::entry).toList()
                : List.<WatchlistEntry>of();
        return new SampleWatchlist(entries);
    }

    @GetMapping("/")
    public String home(
            @RequestParam(name = SYMBOL_PARAMETER, defaultValue = DEFAULT_SYMBOL) String symbol,
            @ModelAttribute(value = WATCHLIST_ATTRIBUTE, binding = false) SampleWatchlist sessionWatchlist,
            Model model,
            Locale locale) {
        var entries = postgresWatchlist.orElse(sessionWatchlist).entries();
        var availableListings = listings();
        var watchedQuotes = availableListings.stream()
                .filter(listing -> entries.contains(listing.entry()))
                .toList();
        var availableQuotes = availableListings.stream()
                .filter(listing -> !entries.contains(listing.entry()))
                .toList();

        model.addAttribute("watchedQuotes", watchedQuotes);
        model.addAttribute("availableQuotes", availableQuotes);

        if (watchedQuotes.isEmpty()) {
            return HOME_VIEW;
        }

        var selected = watchedQuotes.stream()
                .filter(listing -> listing.symbol().equals(symbol))
                .findFirst()
                .orElse(watchedQuotes.getFirst());

        model.addAttribute("assetName", selected.name());
        model.addAttribute("selectedSymbol", selected.symbol());
        model.addAttribute("ticker", selected.ticker());
        model.addAttribute("exchange", selected.exchange());
        model.addAttribute("currency", selected.currency().getCurrencyCode());
        var sampleData = !selected.sampleHistory().isEmpty();
        model.addAttribute("sampleData", sampleData);

        var history = postgresClosingPrices
                .map(repository -> repository.findAll(
                        selected.ticker(), selected.exchange(), selected.currency()))
                .orElseGet(selected::sampleHistory);

        if (!history.isEmpty()) {
            PriceHistoryView.addHistory(model, history, selected.currency(), locale, sampleData);
        }

        return HOME_VIEW;
    }

    @PostMapping("/watchlist/add")
    public String addQuote(
            @RequestParam(SYMBOL_PARAMETER) String symbol,
            @ModelAttribute(value = WATCHLIST_ATTRIBUTE, binding = false) SampleWatchlist sessionWatchlist,
            RedirectAttributes redirectAttributes) {
        var watchlist = postgresWatchlist.orElse(sessionWatchlist);

        findListing(symbol).ifPresent(listing -> {
            watchlist.add(listing.entry());
            redirectAttributes.addAttribute(SYMBOL_PARAMETER, listing.symbol());
        });

        return HOME_REDIRECT;
    }

    @PostMapping("/watchlist/remove")
    public String removeQuote(
            @RequestParam(SYMBOL_PARAMETER) String symbol,
            @ModelAttribute(value = WATCHLIST_ATTRIBUTE, binding = false) SampleWatchlist sessionWatchlist) {
        var watchlist = postgresWatchlist.orElse(sessionWatchlist);
        findListing(symbol).map(Listing::entry).ifPresent(watchlist::remove);

        return HOME_REDIRECT;
    }

    private Optional<Listing> findListing(String symbol) {
        return listings().stream()
                .filter(listing -> listing.symbol().equals(symbol))
                .findFirst();
    }

    public record Listing(
            String symbol, String name, String ticker, String exchange,
            Currency currency, List<ClosingPrice> sampleHistory) {

        WatchlistEntry entry() {
            return new WatchlistEntry(ticker, exchange);
        }
    }
}