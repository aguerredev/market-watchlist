package io.github.aguerredev.market_watchlist.web;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.Currency;
import java.util.List;
import java.util.Optional;

import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet;
import io.github.aguerredev.market_watchlist.factsheets.ISharesFactsheetReader;
import io.github.aguerredev.market_watchlist.quotes.ClosingPrice;
import io.github.aguerredev.market_watchlist.quotes.PostgresClosingPriceRepository;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ClosingPriceImportService;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.hamcrest.Matchers.containsString;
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

    @MockitoBean
    private ClosingPriceImportService importService;

    @Test
    void offersAllDestinationsAndKeepsTheCurrentPageWhenChangingLanguage() throws Exception {
        when(catalog.listings()).thenReturn(List.of(LISTING));
        var mvc = MockMvcBuilders.webAppContextSetup(context).build();
        var destinations = List.of("/", "/etfs/search", "/imports", "/quote-analysis", "/factsheets", "/etfs/compare");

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
    void returnsToTheOriginalAnalysisAfterRegistrationAndImport() throws Exception {
        var url = URI.create("https://www.ishares.com/uk/individual/en/products/251882/sample");
        var isin = "IE00B4L5Y983";
        var xetra = new ImportableListing("EUNL.XETRA", "EUNL", "Xetra", Currency.getInstance("EUR"), "Sample ETF");
        when(ishares.supports(url.toString())).thenReturn(true);
        when(ishares.read(url.toString())).thenReturn(new EtfFactsheet(
                url, "Sample ETF", isin, Optional.empty(), Optional.empty(),
                EtfFactsheet.Distribution.ACCUMULATING, EtfFactsheet.Replication.PHYSICAL, Optional.empty(),
                List.of(), EtfFactsheet.CurrencyHedge.UNKNOWN, Optional.empty(), Optional.empty(), Optional.empty(),
                List.of(new EtfFactsheet.Listing("EUNL", "Deutsche Boerse Xetra", "EUR"))));

        var mvc = MockMvcBuilders.webAppContextSetup(context).build();
        var session = new MockHttpSession();
        mvc.perform(post("/quote-analysis").session(session).param("url", url.toString()))
                .andExpect(redirectedUrl("/quote-analysis"));
        var analysis = mvc.perform(get("/quote-analysis").session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var searchLink = Jsoup.parse(analysis).selectFirst("main a[href^=/etfs/search]");
        assertNotNull(searchLink);
        assertTrue(searchLink.attr("href").startsWith("/etfs/search?query=" + isin + "&setup="));
        var search = mvc.perform(get(searchLink.attr("href")).session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var searchPage = Jsoup.parse(search);
        assertEquals(isin, searchPage.selectFirst("input[name=query]").val());
        var setup = searchPage.selectFirst("input[name=setup]").val();
        var searchToken = searchPage.selectFirst("input[name=formToken]").val();
        assertEquals("/etfs/search?query=" + isin + "&setup=" + setup + "&lang=es-ES",
                searchPage.selectFirst(".language-switch a[lang=es]").attr("href"));
        verifyNoInteractions(searchClient, closingPriceClient, importService);

        when(searchClient.search(isin)).thenReturn(List.of(xetra, LISTING));
        var resultsUrl = "/etfs/search?setup=" + setup + "&query=" + isin;
        mvc.perform(post("/etfs/search").session(session).param("setup", setup)
                        .param("query", isin).param("formToken", searchToken))
                .andExpect(redirectedUrl(resultsUrl));
        var results = mvc.perform(get(resultsUrl).session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(List.of(xetra.providerSymbol()), Jsoup.parse(results).select("input[name=symbol]").eachAttr("value"));
        mvc.perform(post("/etfs/add").session(session).param("setup", setup)
                        .param("symbol", LISTING.providerSymbol()).param("formToken", searchToken))
                .andExpect(status().isNotFound());
        var importUrl = "/imports?symbol=EUNL.XETRA&setup=" + setup;
        mvc.perform(post("/etfs/add").session(session).param("setup", setup)
                        .param("symbol", xetra.providerSymbol()).param("formToken", searchToken))
                .andExpect(redirectedUrl(importUrl));
        verify(catalog).registerAndFollow(xetra);

        when(catalog.listings()).thenReturn(List.of(xetra));
        when(catalog.find(xetra.providerSymbol())).thenReturn(Optional.of(xetra));
        mvc.perform(post("/quote-analysis").session(session).param("url", url.toString()))
                .andExpect(redirectedUrl("/quote-analysis"));
        analysis = mvc.perform(get("/quote-analysis").session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var importLink = Jsoup.parse(analysis).selectFirst("main a[href^=/imports]");
        assertNotNull(importLink);
        assertEquals(importUrl, importLink.attr("href"));
        var imports = mvc.perform(get(importLink.attr("href")).session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var importForm = Jsoup.parse(imports).selectFirst("#import-form");
        assertNotNull(importForm);
        assertEquals(xetra.providerSymbol(), importForm.selectFirst("input[name=symbol]").val());
        assertEquals(setup, importForm.selectFirst("input[name=setup]").val());
        var importToken = importForm.selectFirst("input[name=formToken]").val();

        when(importService.importPrices(xetra)).thenReturn(ClosingPriceImportService.Result.PROVIDER_ERROR,
                ClosingPriceImportService.Result.IMPORTED);
        mvc.perform(post("/imports").session(session).param("setup", setup)
                        .param("symbol", xetra.providerSymbol()).param("formToken", importToken))
                .andExpect(redirectedUrl("/imports?setup=" + setup + "&symbol=EUNL.XETRA"));
        var resumeUrl = "/quote-analysis/resume?setup=" + setup + "&listing=EUNL.XETRA";
        mvc.perform(post("/imports").session(session).param("setup", setup)
                        .param("symbol", xetra.providerSymbol()).param("formToken", importToken))
                .andExpect(redirectedUrl(resumeUrl));

        when(prices.findAll("EUNL", "Xetra", xetra.currency())).thenReturn(List.of(
                new ClosingPrice(LocalDate.of(2026, 11, 30), new BigDecimal("110.00"))));
        mvc.perform(get(resumeUrl).session(session)).andExpect(redirectedUrl("/quote-analysis"));
        mvc.perform(get("/quote-analysis").session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Using saved closing prices for EUNL.XETRA.")))
                .andExpect(content().string(containsString(url.toString())));
        verify(ishares).read(url.toString());
        verify(searchClient).search(isin);
        verifyNoInteractions(closingPriceClient);
    }
}
