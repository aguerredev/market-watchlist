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
import org.jsoup.Jsoup;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.resource.ResourceUrlEncodingFilter;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class WatchlistDashboardTest {

    private static final ImportableListing LISTING = new ImportableListing(
            "VUAA.XETRA", "VUAA", "Xetra", Currency.getInstance("EUR"), "Vanguard S&P 500");
    private static final int COMPLETE_WEEKS = 41;

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private FilterRegistrationBean<ResourceUrlEncodingFilter> resourceUrlEncodingFilter;

    @MockitoBean
    private WatchlistStore watchlist;

    @MockitoBean
    private ImportListingCatalog catalog;

    @MockitoBean
    private PostgresClosingPriceRepository prices;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(resourceUrlEncodingFilter.getFilter())
                .build();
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
                .andExpect(content().string(containsString("10-week simple moving average")))
                .andExpect(content().string(containsString("52-week closing range")))
                .andExpect(content().string(containsString("The available price history covers less than 52 weeks")))
                .andExpect(content().string(containsString("100.00% of the way")))
                .andExpect(content().string(containsString("id=\"chart-overlays\"")))
                .andExpect(content().string(containsString("Moving averages on chart")))
                .andExpect(content().string(containsString("10-week average")))
                .andExpect(content().string(containsString("40-week average")))
                .andExpect(content().string(containsString("40-week simple moving average")))
                .andReturn().getResponse().getContentAsString();

        assertTrue(response.indexOf("class=\"quote-metrics\"") < response.indexOf("id=\"price-history-chart\""));
        assertTrue(response.indexOf("id=\"price-history-chart\"") < response.indexOf("class=\"weekly-grid\""));

        var stylesheet = Jsoup.parse(response).selectFirst("link[rel=stylesheet]");
        assertNotNull(stylesheet);
        var stylesheetUrl = stylesheet.attr("href");
        assertTrue(stylesheetUrl.matches("/css/dashboard-[a-f0-9]+\\.css"), stylesheetUrl);

        mvc.perform(get(stylesheetUrl))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("@media (max-width: 520px)")));
    }

    @Test
    void computesInclusiveRangesFromTheLastStoredCloseAndKeepsTheFullSeries() throws Exception {
        var latest = LocalDate.of(2026, 3, 31);
        var dates = List.of(
                latest.minusYears(1).minusDays(1), latest.minusYears(1),
                latest.minusMonths(3).minusDays(1), latest.minusMonths(3),
                latest.minusMonths(1).minusDays(1), latest.minusMonths(1), latest);
        var history = IntStream.range(0, dates.size())
                .mapToObj(index -> new ClosingPrice(dates.get(index), BigDecimal.valueOf(100L + index)))
                .toList();
        when(prices.findAll(LISTING.ticker(), LISTING.exchange(), LISTING.currency())).thenReturn(history);

        var result = mvc.perform(get("/").param("symbol", LISTING.providerSymbol()))
                .andExpect(status().isOk())
                .andExpect(model().attribute("chartRanges", List.of(
                        new PriceHistoryView.ChartRangeView("1m", 5, false, null, null),
                        new PriceHistoryView.ChartRangeView("3m", 3, false, null, null),
                        new PriceHistoryView.ChartRangeView("1y", 1, true, null, null))))
                .andReturn();
        assertEquals(history.stream().map(ClosingPrice::price).toList(),
                result.getModelAndView().getModel().get("chartPrices"));
    }

    @Test
    void rendersTheSameListingAndBothWeeklyPeriodsInSpanish() throws Exception {
        mvc.perform(get("/").param("symbol", LISTING.providerSymbol()).param("lang", "es-ES"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("lang=\"es-ES\"")))
                .andExpect(content().string(containsString("1 mes")))
                .andExpect(content().string(containsString("3 meses")))
                .andExpect(content().string(containsString("1 año")))
                .andExpect(content().string(containsString("Vanguard S&amp;P 500")))
                .andExpect(content().string(containsString("Media móvil simple de 10 semanas")))
                .andExpect(content().string(containsString("Media móvil simple de 40 semanas")));
    }
}
