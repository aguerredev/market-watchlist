package io.github.aguerredev.market_watchlist.web;

import java.util.Currency;
import java.util.List;

import io.github.aguerredev.market_watchlist.quotes.PostgresClosingPriceRepository;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ImportListingCatalog;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ImportableListing;
import io.github.aguerredev.market_watchlist.watchlist.PostgresWatchlistStore;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
        "spring.flyway.enabled=false",
        "EODHD_API_TOKEN=test-token"
})
@ActiveProfiles({"postgres", "eodhd"})
class SiteNavigationTest {

    private static final ImportableListing LISTING = new ImportableListing(
            "VUAA.XETRA", "VUAA", "Xetra", Currency.getInstance("EUR"), "Sample ETF");

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private PostgresWatchlistStore watchlist;

    @MockitoBean
    private PostgresClosingPriceRepository prices;

    @MockitoBean
    private ImportListingCatalog catalog;

    @Test
    void offersAllDestinationsAndKeepsTheCurrentPageWhenChangingLanguage() throws Exception {
        when(catalog.listings()).thenReturn(List.of(LISTING));
        var mvc = MockMvcBuilders.webAppContextSetup(context).build();
        var destinations = List.of("/", "/etfs/search", "/imports", "/quote-analysis", "/factsheets");

        for (var destination : destinations) {
            var response = mvc.perform(get(destination).param("lang", "es-ES"))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            var header = Jsoup.parse(response).selectFirst("header.site-header");
            assertNotNull(header, destination);
            assertEquals(destinations, header.select(".brand a, .market-actions a").eachAttr("href"));
            assertEquals(destination, header.selectFirst("a[aria-current=page]").attr("href"));
            assertEquals("Analizar una cotización", header.selectFirst("a[href=/quote-analysis]").text());
            var languageLink = header.selectFirst(".language-switch a[lang=en]").attr("href");
            assertEquals(destination + (destination.equals("/imports")
                    ? "?symbol=VUAA.XETRA&lang=en-US" : "?lang=en-US"), languageLink);
        }
    }
}
