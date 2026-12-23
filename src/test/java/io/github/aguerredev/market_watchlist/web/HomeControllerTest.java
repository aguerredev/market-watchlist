package io.github.aguerredev.market_watchlist.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import io.github.aguerredev.market_watchlist.quotes.ClosingPrice;
import io.github.aguerredev.market_watchlist.quotes.PostgresClosingPriceRepository;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ImportListingCatalog;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ImportableListing;
import io.github.aguerredev.market_watchlist.watchlist.SampleWatchlist;
import io.github.aguerredev.market_watchlist.watchlist.WatchlistEntry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HomeControllerTest {

    private static final String SYMBOL = "VUAA.XETRA";
    private static final WatchlistEntry ENTRY = new WatchlistEntry("VUAA", "Xetra");
    private static final Currency EUR = Currency.getInstance("EUR");

    private static final List<ClosingPrice> HISTORY = List.of(
            new ClosingPrice(LocalDate.of(2026, 12, 7), new BigDecimal("98.00")),
            new ClosingPrice(LocalDate.of(2026, 12, 8), new BigDecimal("99.00")),
            new ClosingPrice(LocalDate.of(2026, 12, 9), new BigDecimal("100.00")),
            new ClosingPrice(LocalDate.of(2026, 12, 10), new BigDecimal("102.50"))
    );

    private final PostgresClosingPriceRepository prices = mock(PostgresClosingPriceRepository.class);
    private final SampleWatchlist storedWatchlist = new SampleWatchlist(List.of());
    private final ImportListingCatalog catalog = mock(ImportListingCatalog.class);
    private final HomeController controller = new HomeController(
            Optional.of(storedWatchlist), Optional.of(prices),
            Optional.of(catalog));

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        when(catalog.listings()).thenReturn(List.of(new ImportableListing(
                SYMBOL, ENTRY.ticker(), ENTRY.exchange(), EUR, "Vanguard S&P 500 UCITS ETF")));
    }

    @Test
    void addsTheListingByTickerAndExchangeAndRedirectsWithItsSymbol() {
        var redirect = new RedirectAttributesModelMap();

        assertEquals("redirect:/", controller.addQuote(
                SYMBOL, controller.createWatchlist(), redirect));

        assertTrue(storedWatchlist.entries().contains(ENTRY));
        assertEquals(SYMBOL, redirect.asMap().get("symbol"));
    }

    @Test
    void leavesDemoListingsOutOfThePostgresWatchlist() {
        storedWatchlist.add(new WatchlistEntry("DEMO", "Xetra"));
        var model = new ExtendedModelMap();

        controller.home("DEMO", controller.createWatchlist(), model, Locale.US);

        assertEquals(List.of(), model.get("watchedQuotes"));
        var available = (List<?>) model.get("availableQuotes");
        assertEquals(1, available.size());
        assertEquals(SYMBOL, ((HomeController.Listing) available.getFirst()).symbol());
    }

    @ParameterizedTest
    @CsvSource({
            "0, false, false, false, false",
            "1, true,  false, false, false",
            "2, true,  true,  false, false",
            "3, true,  true,  true,  false",
            "4, true,  true,  true,  true"
    })
    void displaysOnlyTheValuesSupportedByTheAvailableHistory(
            int closeCount, boolean hasClose, boolean hasChange,
            boolean hasAverage, boolean hasTrend) {
        storedWatchlist.add(ENTRY);
        when(prices.findAll(ENTRY.ticker(), ENTRY.exchange(), EUR))
                .thenReturn(HISTORY.subList(0, closeCount));
        var model = new ExtendedModelMap();

        assertEquals("index", controller.home(
                SYMBOL, controller.createWatchlist(), model, Locale.US));

        assertEquals(SYMBOL, model.get("selectedSymbol"));
        assertEquals(false, model.get("sampleData"));
        assertEquals(hasClose, model.containsAttribute("latestClose"));
        assertEquals(hasClose, model.containsAttribute("latestDate"));
        assertEquals(hasClose, model.containsAttribute("chartPrices"));
        assertEquals(hasChange, model.containsAttribute("dailyChange"));
        assertEquals(hasAverage, model.containsAttribute("movingAverage"));
        assertEquals(hasTrend, model.containsAttribute("movingAverageTrendKey"));
    }
}