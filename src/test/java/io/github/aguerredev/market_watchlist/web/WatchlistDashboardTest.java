package io.github.aguerredev.market_watchlist.web;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.Currency;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import io.github.aguerredev.market_watchlist.quotes.ClosingPrice;
import io.github.aguerredev.market_watchlist.quotes.PostgresClosingPriceRepository;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ImportListingCatalog;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ImportableListing;
import io.github.aguerredev.market_watchlist.watchlist.WatchlistEntry;
import io.github.aguerredev.market_watchlist.watchlist.WatchlistStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class WatchlistDashboardTest {

    private static final ImportableListing LISTING = new ImportableListing(
            "VUAA.XETRA", "VUAA", "Xetra", Currency.getInstance("EUR"), "Vanguard S&P 500");
    private static final int COMPLETE_WEEKS = 41;

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private WatchlistStore watchlist;

    @MockitoBean
    private ImportListingCatalog catalog;

    @MockitoBean
    private PostgresClosingPriceRepository prices;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        var lastFriday = LocalDate.now(ZoneOffset.UTC)
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                .minusDays(3);
        var history = IntStream.range(0, COMPLETE_WEEKS)
                .mapToObj(index -> new ClosingPrice(
                        lastFriday.minusWeeks(COMPLETE_WEEKS - 1 - index),
                        BigDecimal.valueOf(100L + index)))
                .toList();

        when(catalog.listings()).thenReturn(List.of(LISTING));
        when(watchlist.entries()).thenReturn(Set.of(new WatchlistEntry(LISTING.ticker(), LISTING.exchange())));
        when(prices.findAll(LISTING.ticker(), LISTING.exchange(), LISTING.currency())).thenReturn(history);
    }

    @Test
    void placesThePriceAndChartBeforeTheWeeklyComparison() throws Exception {
        var response = mvc.perform(get("/").param("symbol", LISTING.providerSymbol()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/css/dashboard.css")))
                .andExpect(content().string(containsString("10-week simple moving average")))
                .andExpect(content().string(containsString("40-week simple moving average")))
                .andReturn().getResponse().getContentAsString();

        assertTrue(response.indexOf("class=\"quote-metrics\"") < response.indexOf("id=\"price-history-chart\""));
        assertTrue(response.indexOf("id=\"price-history-chart\"") < response.indexOf("class=\"weekly-grid\""));

        mvc.perform(get("/css/dashboard.css"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("@media (max-width: 520px)")));
    }

    @Test
    void rendersTheSameListingAndBothWeeklyPeriodsInSpanish() throws Exception {
        mvc.perform(get("/").param("symbol", LISTING.providerSymbol()).param("lang", "es-ES"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("lang=\"es-ES\"")))
                .andExpect(content().string(containsString("Vanguard S&amp;P 500")))
                .andExpect(content().string(containsString("Media móvil simple de 10 semanas")))
                .andExpect(content().string(containsString("Media móvil simple de 40 semanas")));
    }
}
