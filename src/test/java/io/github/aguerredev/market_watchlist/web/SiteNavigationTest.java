package io.github.aguerredev.market_watchlist.web;

import java.net.URI;
import java.util.Currency;
import java.util.List;
import java.util.Optional;

import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet;
import io.github.aguerredev.market_watchlist.factsheets.ISharesFactsheetReader;
import io.github.aguerredev.market_watchlist.quotes.PostgresClosingPriceRepository;
import io.github.aguerredev.market_watchlist.quotes.eodhd.EodhdClosingPriceClient;
import io.github.aguerredev.market_watchlist.quotes.eodhd.EodhdEtfSearchClient;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ImportListingCatalog;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ImportableListing;
import io.github.aguerredev.market_watchlist.watchlist.PostgresWatchlistStore;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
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

    @MockitoBean
    private ISharesFactsheetReader ishares;

    @MockitoBean
    private EodhdEtfSearchClient searchClient;

    @MockitoBean
    private EodhdClosingPriceClient closingPriceClient;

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

    @Test
    void linksToTheMissingSetupStepWithoutCallingEodhd() throws Exception {
        var url = URI.create("https://www.ishares.com/uk/individual/en/products/251882/sample");
        var isin = "IE00B4L5Y983";
        var xetra = new ImportableListing("EUNL.XETRA", "EUNL", "Xetra", Currency.getInstance("EUR"), "Sample ETF");
        when(ishares.supports(url.toString())).thenReturn(true);
        when(ishares.read(url.toString())).thenReturn(new EtfFactsheet(
                url, "Sample ETF", isin, Optional.empty(), Optional.empty(),
                EtfFactsheet.Distribution.ACCUMULATING, EtfFactsheet.Replication.PHYSICAL, Optional.empty(),
                List.of(), EtfFactsheet.CurrencyHedge.UNKNOWN, Optional.empty(), Optional.empty(),
                List.of(new EtfFactsheet.Listing("EUNL", "Deutsche Boerse Xetra", "EUR"))));

        var mvc = MockMvcBuilders.webAppContextSetup(context).build();
        var session = new MockHttpSession();
        mvc.perform(post("/quote-analysis").session(session).param("url", url.toString()))
                .andExpect(redirectedUrl("/quote-analysis"));
        var analysis = mvc.perform(get("/quote-analysis").session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var searchLink = Jsoup.parse(analysis).selectFirst("main a[href^=/etfs/search]");
        assertNotNull(searchLink);
        assertEquals("/etfs/search?query=" + isin, searchLink.attr("href"));
        var search = mvc.perform(get(searchLink.attr("href")).session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var searchPage = Jsoup.parse(search);
        assertEquals(isin, searchPage.selectFirst("input[name=query]").val());
        assertEquals("/etfs/search?query=" + isin + "&lang=es-ES",
                searchPage.selectFirst(".language-switch a[lang=es]").attr("href"));

        when(catalog.listings()).thenReturn(List.of(xetra));
        when(catalog.find(xetra.providerSymbol())).thenReturn(Optional.of(xetra));
        mvc.perform(post("/quote-analysis").session(session).param("url", url.toString()))
                .andExpect(redirectedUrl("/quote-analysis"));
        analysis = mvc.perform(get("/quote-analysis").session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var importLink = Jsoup.parse(analysis).selectFirst("main a[href^=/imports]");
        assertNotNull(importLink);
        assertEquals("/imports?symbol=EUNL.XETRA", importLink.attr("href"));
        var imports = mvc.perform(get(importLink.attr("href")).session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(xetra.providerSymbol(), Jsoup.parse(imports).selectFirst("#import-form input[name=symbol]").val());

        verifyNoInteractions(searchClient, closingPriceClient);
    }
}
