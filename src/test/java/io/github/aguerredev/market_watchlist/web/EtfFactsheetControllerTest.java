package io.github.aguerredev.market_watchlist.web;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.Currency;
import java.util.List;
import java.util.Optional;

import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet;
import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet.Distribution;
import io.github.aguerredev.market_watchlist.factsheets.ISharesFactsheetReader;
import io.github.aguerredev.market_watchlist.factsheets.VanguardFactsheetReader;
import io.github.aguerredev.market_watchlist.quotes.ClosingPrice;
import io.github.aguerredev.market_watchlist.quotes.ExternalQuoteHistory;
import io.github.aguerredev.market_watchlist.quotes.PostgresClosingPriceRepository;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ImportListingCatalog;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ImportableListing;
import io.github.aguerredev.market_watchlist.vanguard.VanguardQuoteReader;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class EtfFactsheetControllerTest {

    private static final URI SOURCE = URI.create(
            "https://www.vanguard.co.uk/professional/product/etf/equity/9694/IE00BFMXXD54");
    private static final String PATH = "/factsheets";

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private VanguardFactsheetReader reader;

    @MockitoBean
    private VanguardQuoteReader quoteReader;

    @MockitoBean
    private ISharesFactsheetReader isharesReader;

    @MockitoBean
    private ImportListingCatalog catalog;

    @MockitoBean
    private PostgresClosingPriceRepository prices;

    @Test
    void explainsAnEtfAndSwitchesLanguagesWithoutFetchingAgain() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(context).build();
        var session = new MockHttpSession();
        when(reader.supports(SOURCE.toString())).thenReturn(true);
        when(reader.read(SOURCE.toString())).thenReturn(new EtfFactsheet(
                SOURCE, "Vanguard ETF", "IE00BFMXXD54", Optional.of("S&P 500 Net Total Return"),
                Optional.of(new BigDecimal("0.0007")), Distribution.ACCUMULATING,
                EtfFactsheet.Replication.PHYSICAL, Optional.of("USD"), List.of("EUR", "USD"),
                EtfFactsheet.CurrencyHedge.UNKNOWN, Optional.of(new EtfFactsheet.HoldingsSnapshot(
                        LocalDate.of(2026, 11, 30), List.of(
                        new EtfFactsheet.Holding("First", new BigDecimal("0.12")),
                        new EtfFactsheet.Holding("Second", new BigDecimal("0.10")),
                        new EtfFactsheet.Holding("Third", new BigDecimal("0.07")),
                        new EtfFactsheet.Holding("Fourth", new BigDecimal("0.04")),
                        new EtfFactsheet.Holding("Fifth", new BigDecimal("0.027"))))),
                Optional.of(new EtfFactsheet.CountryAllocation(LocalDate.of(2026, 10, 30),
                        List.of(new EtfFactsheet.CountryWeight("United States", new BigDecimal("0.805"))))),
                Optional.of(new EtfFactsheet.SectorAllocation(LocalDate.of(2026, 11, 28), List.of(
                        new EtfFactsheet.SectorWeight("Energy", new BigDecimal("0.06")),
                        new EtfFactsheet.SectorWeight("Industrials", new BigDecimal("0.11")),
                        new EtfFactsheet.SectorWeight("Financials", new BigDecimal("0.1595")),
                        new EtfFactsheet.SectorWeight("Technology", new BigDecimal("0.2811")),
                        new EtfFactsheet.SectorWeight("Health Care", new BigDecimal("0.1033")),
                        new EtfFactsheet.SectorWeight("Consumer Discretionary", new BigDecimal("0.0931"))))),
                List.of()));

        mvc.perform(post(PATH).session(session).param("url", SOURCE.toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(PATH));
        var page = mvc.perform(get(PATH).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("IE00BFMXXD54")))
                .andExpect(content().string(containsString("0.07%")))
                .andExpect(content().string(containsString("Accumulating")))
                .andExpect(content().string(containsString("EUR, USD")))
                .andExpect(content().string(containsString("representative sample")))
                .andExpect(content().string(containsString("Not stated")))
                .andExpect(content().string(containsString("Largest positions shown: 5. Combined weight: 35.7%")))
                .andExpect(content().string(containsString("Holdings as of Nov 30, 2026")))
                .andExpect(content().string(containsString("Allocation as of Oct 30, 2026")))
                .andExpect(content().string(containsString("United States")))
                .andExpect(content().string(containsString("80.5%")))
                .andReturn().getResponse().getContentAsString();
        var document = Jsoup.parse(page);
        var compareLink = document.selectFirst("header.factsheet-summary a[href^=/etfs/compare]");
        assertNotNull(compareLink);
        var prefilled = mvc.perform(get(compareLink.attr("href")).session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var comparisonPage = Jsoup.parse(prefilled);
        assertEquals(SOURCE.toString(), comparisonPage.selectFirst("#left-url").val());
        assertNotNull(comparisonPage.selectFirst("#right-url[autofocus]"));
        assertEquals(List.of("Fund and benchmark", "Costs, dividends, and currencies", "Portfolio exposure"),
                document.select(".factsheet-result section h2").eachText());
        assertEquals(3, document.select(".factsheet-result details:not([open])").size());
        assertEquals(0, document.select(".factsheet-section-fields .indicator-description").size());
        assertEquals(1, document.select(".factsheet-help dd:contains(representative sample)").size());
        var sectorCard = document.selectFirst("div:has(> dt:matches(^Sector allocation$)):has(ul)");
        assertNotNull(sectorCard);
        assertEquals(List.of("Technology 28.11%", "Financials 15.95%", "Industrials 11%",
                "Health Care 10.33%", "Consumer Discretionary 9.31%"), sectorCard.select("li").eachText());
        mvc.perform(get(PATH).session(session).param("lang", "es-ES"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Índice de referencia")))
                .andExpect(content().string(containsString("Acumulación")))
                .andExpect(content().string(containsString("500 grandes empresas de Estados Unidos")))
                .andExpect(content().string(containsString("dividendos reinvertidos")))
                .andExpect(content().string(containsString("Mayores posiciones mostradas: 5. Peso conjunto: 35,7")))
                .andExpect(content().string(containsString("Posiciones al 30 nov 2026")))
                .andExpect(content().string(containsString("Distribución por países")))
                .andExpect(content().string(containsString("Distribución por sectores")))
                .andExpect(content().string(containsString("Distribución al 28 nov 2026")))
                .andExpect(content().string(containsString("28,11")))
                .andExpect(content().string(containsString("Distribución al 30 oct 2026")))
                .andExpect(content().string(containsString("80,5")))
                .andExpect(content().string(containsString("0,07")));

        verify(reader, times(2)).supports(SOURCE.toString());
        verify(reader).read(SOURCE.toString());
        verifyNoMoreInteractions(reader);
    }

    @Test
    void opensTheOtherResultUsingThePublishedSourceUrlInBothDirections() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(context).build();
        var session = new MockHttpSession();
        var source = SOURCE.toString();
        when(reader.supports(source)).thenReturn(true);
        when(reader.read(source)).thenReturn(new EtfFactsheet(
                SOURCE, "Vanguard ETF", "IE00BFMXXD54", Optional.empty(), Optional.empty(),
                Distribution.ACCUMULATING, EtfFactsheet.Replication.PHYSICAL, Optional.empty(), List.of(),
                EtfFactsheet.CurrencyHedge.UNKNOWN, Optional.empty(), Optional.empty(), Optional.empty(), List.of()));
        when(quoteReader.supports(source)).thenReturn(true);
        when(quoteReader.read(source)).thenReturn(Optional.of(new ExternalQuoteHistory(
                SOURCE, "Vanguard ETF", Currency.getInstance("GBP"),
                List.of(new ClosingPrice(LocalDate.of(2026, 11, 30), new BigDecimal("110.00"))), false)));

        mvc.perform(post(PATH).session(session).param("url", source))
                .andExpect(redirectedUrl(PATH));
        var factsheet = mvc.perform(get(PATH).session(session))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var analyze = Jsoup.parse(factsheet).selectFirst("article form[action=/quote-analysis][method=post]");
        assertNotNull(analyze);
        assertEquals("Analyze this quote", analyze.selectFirst("button").text());
        assertEquals(source, analyze.selectFirst("input[name=url]").val());

        mvc.perform(post(analyze.attr("action")).session(session).param("url", analyze.selectFirst("input[name=url]").val()))
                .andExpect(redirectedUrl(ExternalQuoteController.PATH));
        var quote = mvc.perform(get(ExternalQuoteController.PATH).session(session).param("lang", "es-ES"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Cierres publicados: 1.")))
                .andReturn().getResponse().getContentAsString();
        var explain = Jsoup.parse(quote).selectFirst("article form[action=/factsheets][method=post]");
        assertNotNull(explain);
        assertEquals("Entender este ETF", explain.selectFirst("button").text());
        assertEquals(source, explain.selectFirst("input[name=url]").val());

        mvc.perform(post(explain.attr("action")).session(session).param("url", explain.selectFirst("input[name=url]").val()))
                .andExpect(redirectedUrl(PATH));
        mvc.perform(get(PATH).session(session).param("lang", "es-ES"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("IE00BFMXXD54")))
                .andExpect(content().string(containsString("Analizar esta cotización")));
    }

    @Test
    void analyzesSavedMarketClosesForThePublishedListing() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(context).build();
        var session = new MockHttpSession();
        var source = URI.create("https://www.ishares.com/uk/individual/en/products/251882/ishares-msci-world-ucits-etf-acc-fund");
        when(isharesReader.supports(source.toString())).thenReturn(true);
        when(isharesReader.read(source.toString())).thenReturn(new EtfFactsheet(
                source, "iShares Core MSCI World UCITS ETF", "IE00B4L5Y983",
                Optional.empty(), Optional.empty(), Distribution.ACCUMULATING, EtfFactsheet.Replication.PHYSICAL,
                Optional.empty(), List.of(), EtfFactsheet.CurrencyHedge.UNKNOWN, Optional.empty(), Optional.empty(), Optional.empty(),
                List.of(new EtfFactsheet.Listing("EUNL", "Deutsche Boerse Xetra", "EUR"))));

        mvc.perform(post(ExternalQuoteController.PATH).session(session).param("url", source.toString()))
                .andExpect(redirectedUrl(ExternalQuoteController.PATH));
        var quote = mvc.perform(get(ExternalQuoteController.PATH).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("This source requires saved market prices.")))
                .andReturn().getResponse().getContentAsString();
        var explain = Jsoup.parse(quote).selectFirst("form[action=/factsheets][method=post]");
        assertNotNull(explain);
        assertEquals(source.toString(), explain.selectFirst("input[name=url]").val());

        mvc.perform(post(explain.attr("action")).session(session).param("url", source.toString()))
                .andExpect(redirectedUrl(PATH));
        var factsheet = mvc.perform(get(PATH).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("IE00B4L5Y983")))
                .andReturn().getResponse().getContentAsString();
        var analyze = Jsoup.parse(factsheet).selectFirst("article form[action=/quote-analysis]");
        assertNotNull(analyze);
        assertEquals(source.toString(), analyze.selectFirst("input[name=url]").val());

        var eur = Currency.getInstance("EUR");
        when(catalog.listings()).thenReturn(List.of(
                new ImportableListing("EUNL.LSE", "EUNL", "LSE", eur, "Different listing"),
                new ImportableListing("EUNL.XETRA", "EUNL", "Xetra", eur, "iShares MSCI World")));
        when(prices.findAll("EUNL", "Xetra", eur)).thenReturn(List.of(
                new ClosingPrice(LocalDate.of(2026, 11, 27), new BigDecimal("110.00")),
                new ClosingPrice(LocalDate.of(2026, 11, 30), new BigDecimal("111.00"))));

        mvc.perform(post(analyze.attr("action")).session(session).param("url", source.toString()))
                .andExpect(redirectedUrl(ExternalQuoteController.PATH));
        mvc.perform(get(ExternalQuoteController.PATH).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Using saved closing prices for EUNL.XETRA.")))
                .andExpect(content().string(containsString("Saved closes: 2. Trading currency: EUR.")))
                .andExpect(content().string(containsString("price-history-chart")));
        verify(isharesReader, times(2)).read(source.toString());
        verify(prices).findAll("EUNL", "Xetra", eur);
    }

    @Test
    void switchesBetweenSavedListingsWithoutReloadingTheIssuerPage() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(context).build();
        var session = new MockHttpSession();
        var source = "https://www.ishares.com/uk/individual/en/products/251882/sample";
        var eur = Currency.getInstance("EUR");
        var xetra = new ImportableListing("EUNL.XETRA", "EUNL", "Xetra", eur, "Sample ETF");
        var amsterdam = new ImportableListing("IWDA.AS", "IWDA", "AS", eur, "Sample ETF");
        var withoutPrices = new ImportableListing("SAMPLE.XETRA", "SAMPLE", "Xetra", eur, "Sample ETF");

        when(isharesReader.supports(source)).thenReturn(true);
        when(isharesReader.read(source)).thenReturn(new EtfFactsheet(
                URI.create(source), "Sample ETF", "IE00B4L5Y983",
                Optional.empty(), Optional.empty(), Distribution.ACCUMULATING, EtfFactsheet.Replication.PHYSICAL,
                Optional.empty(), List.of(), EtfFactsheet.CurrencyHedge.UNKNOWN, Optional.empty(), Optional.empty(), Optional.empty(),
                List.of(new EtfFactsheet.Listing("EUNL", "Deutsche Boerse Xetra", "EUR"),
                        new EtfFactsheet.Listing("IWDA", "Euronext Amsterdam", "EUR"),
                        new EtfFactsheet.Listing("SAMPLE", "Deutsche Boerse Xetra", "EUR"))));
        when(catalog.listings()).thenReturn(List.of(xetra, amsterdam, withoutPrices));
        var lastDate = LocalDate.of(2026, 11, 30);
        when(prices.latestDate("EUNL", "Xetra", eur)).thenReturn(Optional.of(lastDate));
        when(prices.latestDate("IWDA", "AS", eur)).thenReturn(Optional.of(lastDate));
        var xetraCloses = List.of(new ClosingPrice(lastDate, new BigDecimal("111.00")));
        var amsterdamCloses = List.of(new ClosingPrice(lastDate.minusMonths(1), new BigDecimal("200.00")),
                new ClosingPrice(lastDate, new BigDecimal("250.00")));
        when(prices.findAll("EUNL", "Xetra", eur)).thenReturn(xetraCloses);
        when(prices.findAll("IWDA", "AS", eur)).thenReturn(amsterdamCloses);

        mvc.perform(post(ExternalQuoteController.PATH).session(session).param("url", source)
                        .param("listing", xetra.providerSymbol()))
                .andExpect(redirectedUrl(ExternalQuoteController.PATH));
        var page = mvc.perform(get(ExternalQuoteController.PATH).session(session))
                .andExpect(status().isOk())
                .andExpect(model().attribute("chartPrices", List.of(new BigDecimal("111.00"))))
                .andReturn().getResponse().getContentAsString();
        var selector = Jsoup.parse(page).selectFirst("form[action=/quote-analysis/listing]");
        assertNotNull(selector);
        assertEquals(xetra.providerSymbol(), selector.selectFirst("option[selected]").val());
        assertEquals(List.of("EUNL · Xetra · EUR", "IWDA · AS · EUR"), selector.select("option").eachText());

        mvc.perform(post(selector.attr("action")).session(session).param("url", source)
                        .param("listing", amsterdam.providerSymbol()))
                .andExpect(redirectedUrl(ExternalQuoteController.PATH));
        page = mvc.perform(get(ExternalQuoteController.PATH).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Using saved closing prices for IWDA.AS.")))
                .andExpect(model().attribute("chartPrices", List.of(new BigDecimal("200.00"), new BigDecimal("250.00"))))
                .andExpect(content().string(containsString("+25.00%")))
                .andReturn().getResponse().getContentAsString();
        assertEquals(amsterdam.providerSymbol(), Jsoup.parse(page).selectFirst("#switch-listing option[selected]").val());

        mvc.perform(post(ExternalQuoteController.LISTING_PATH).session(session).param("url", source)
                        .param("listing", "UNRELATED.XETRA"))
                .andExpect(redirectedUrl(ExternalQuoteController.PATH));
        mvc.perform(get(ExternalQuoteController.PATH).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The chart still shows the previous listing.")))
                .andExpect(content().string(containsString("Using saved closing prices for IWDA.AS.")));

        verify(isharesReader).read(source);
        verify(quoteReader).supports(source);
        verifyNoMoreInteractions(quoteReader);
    }

    @Test
    void comparesTwoSourcesAndLocalizesMissingFieldsWithoutReadingAgain() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(context).build();
        var session = new MockHttpSession();
        var right = URI.create("https://www.ishares.com/uk/individual/en/products/251882/sample");
        when(reader.supports(SOURCE.toString())).thenReturn(true);
        when(reader.read(SOURCE.toString())).thenReturn(comparisonFund(SOURCE, "First fund", Optional.of("S&P 500")));
        when(isharesReader.supports(right.toString())).thenReturn(true);
        when(isharesReader.read(right.toString())).thenReturn(new EtfFactsheet(
                right, "Second fund", "IE00B4L5Y983", Optional.empty(), Optional.of(new BigDecimal("0.0007")),
                Distribution.ACCUMULATING, EtfFactsheet.Replication.PHYSICAL, Optional.empty(), List.of(),
                EtfFactsheet.CurrencyHedge.UNKNOWN,
                Optional.of(new EtfFactsheet.HoldingsSnapshot(LocalDate.of(2026, 12, 21), List.of(
                        new EtfFactsheet.Holding("EXAMPLE CORP", new BigDecimal("0.03")),
                        new EtfFactsheet.Holding("Separate Class B", new BigDecimal("0.02"))))),
                Optional.of(new EtfFactsheet.CountryAllocation(LocalDate.of(2026, 12, 22), List.of(
                        new EtfFactsheet.CountryWeight("United States", new BigDecimal("0.7282")),
                        new EtfFactsheet.CountryWeight("Japan", new BigDecimal("0.0564")),
                        new EtfFactsheet.CountryWeight("Canada", new BigDecimal("0.031"))))),
                Optional.of(new EtfFactsheet.SectorAllocation(LocalDate.of(2026, 12, 21), List.of(
                        new EtfFactsheet.SectorWeight("Other", new BigDecimal("0.4544")),
                        new EtfFactsheet.SectorWeight("Industrials", new BigDecimal("0.105")),
                        new EtfFactsheet.SectorWeight("Financials", new BigDecimal("0.1595")),
                        new EtfFactsheet.SectorWeight("Information Technology", new BigDecimal("0.2811"))))),
                List.of(new EtfFactsheet.Listing("EUNL", "Deutsche Boerse Xetra", "EUR"),
                        new EtfFactsheet.Listing("IWDA", "Euronext Amsterdam", "EUR"))));
        var eur = Currency.getInstance("EUR");
        var start = LocalDate.of(2026, 10, 29);
        var end = LocalDate.of(2026, 11, 30);
        when(quoteReader.supports(SOURCE.toString())).thenReturn(true);
        when(quoteReader.read(SOURCE.toString())).thenReturn(Optional.of(new ExternalQuoteHistory(
                SOURCE, "First fund", eur, List.of(new ClosingPrice(start, new BigDecimal("100")),
                        new ClosingPrice(end, new BigDecimal("110")),
                        new ClosingPrice(end.plusDays(1), new BigDecimal("500"))), false)));
        when(catalog.listings()).thenReturn(List.of(
                new ImportableListing("EUNL.XETRA", "EUNL", "Xetra", eur, "Second fund"),
                new ImportableListing("IWDA.AS", "IWDA", "AS", eur, "Second fund")));
        when(prices.latestDate("EUNL", "Xetra", eur)).thenReturn(Optional.of(end));
        when(prices.latestDate("IWDA", "AS", eur)).thenReturn(Optional.of(end));
        when(prices.findAll("EUNL", "Xetra", eur)).thenReturn(List.of(
                new ClosingPrice(start, new BigDecimal("200")),
                new ClosingPrice(start.plusDays(1), new BigDecimal("999")),
                new ClosingPrice(end, new BigDecimal("180"))));
        when(prices.findAll("IWDA", "AS", eur)).thenReturn(List.of(
                new ClosingPrice(start, new BigDecimal("100")), new ClosingPrice(end, new BigDecimal("105"))));
        var path = EtfComparisonController.PATH;

        mvc.perform(post(path).session(session).param("leftUrl", SOURCE.toString()).param("rightUrl", right.toString()))
                .andExpect(redirectedUrl(path));
        var page = mvc.perform(get(path).session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var table = Jsoup.parse(page).selectFirst(".comparison-table");
        assertNotNull(table);
        assertEquals(List.of("First fund", "Second fund"), table.select("thead a").eachText());
        assertEquals(List.of("S&P 500", "Unavailable"), table.select("tbody tr").first().select("td").eachText());
        assertEquals(5, table.select("tbody tr").size());
        var costs = Jsoup.parse(page).selectFirst("section[aria-labelledby=comparison-ongoing-costs]");
        assertNotNull(costs);
        assertEquals("Second fund costs about 1.30 less per year in ongoing charges for every 1,000 invested.",
                costs.selectFirst("p").text());
        var geo = Jsoup.parse(page).selectFirst("table[aria-labelledby=comparison-geography]");
        assertNotNull(geo);
        assertEquals(List.of("United States 100% 72.82%", "Japan 0% 5.64%", "Canada Unavailable 3.1%"),
                geo.select("tbody tr").eachText());
        assertEquals(List.of("Allocation as of Nov 30, 2026.", "Allocation as of Dec 22, 2026."),
                geo.select("thead .indicator-meta").eachText());
        var sectors = Jsoup.parse(page).selectFirst("table[aria-labelledby=comparison-sectors]");
        assertNotNull(sectors);
        assertEquals(List.of("Information Technology Unavailable 28.11%", "Financials Unavailable 15.95%",
                        "Industrials Unavailable 10.5%"),
                sectors.select("tbody tr").eachText());
        assertEquals(List.of("Unavailable", "Allocation as of Dec 21, 2026."),
                sectors.select("thead .indicator-meta").eachText());
        var concentration = Jsoup.parse(page).selectFirst("section[aria-labelledby=comparison-sector-concentration]");
        assertNotNull(concentration);
        assertEquals(List.of("First fund", "Second fund"), concentration.select("thead th").eachText());
        assertEquals(List.of("Not enough published sector data to calculate concentration.",
                        "Largest sector: Information Technology (28.11%).",
                        "The three largest sectors make up 54.56% of the fund."),
                concentration.select("td p").eachText());
        var holdings = Jsoup.parse(page).selectFirst("table[aria-labelledby=comparison-holdings]");
        assertNotNull(holdings);
        assertEquals(List.of("Example 6% 3%"), holdings.select("tbody tr").eachText());
        var defaultAllocation = Jsoup.parse(page).selectFirst("#comparison-allocation");
        assertNotNull(defaultAllocation);
        assertEquals("50", defaultAllocation.selectFirst("input").val());
        assertEquals(List.of("Example 4.5%"), defaultAllocation.select("table[aria-labelledby=allocation-holdings] tbody tr").eachText());

        mvc.perform(post(path + "/allocation").session(session).param("leftPercent", "60"))
                .andExpect(redirectedUrl(path + "#comparison-allocation"));
        var updatedPage = mvc.perform(get(path).session(session)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var updatedAllocation = Jsoup.parse(updatedPage).selectFirst("#comparison-allocation");
        assertNotNull(updatedAllocation);
        assertEquals("60", updatedAllocation.selectFirst("input").val());
        assertEquals(List.of("Example 4.8%"), updatedAllocation.select("table[aria-labelledby=allocation-holdings] tbody tr").eachText());
        assertTrue(updatedAllocation.text().contains("About 0.148% per year"));
        var blendedGeography = updatedAllocation.selectFirst("table[aria-labelledby=allocation-geography]");
        assertNotNull(blendedGeography);
        assertEquals(List.of("United States 100% 72.82% 89.13%", "Japan 0% 5.64% 2.26%",
                        "Canada Unavailable 3.1% Unavailable"),
                blendedGeography.select("tbody tr").eachText());
        assertEquals(List.of("Allocation as of Nov 30, 2026.", "Allocation as of Dec 22, 2026."),
                blendedGeography.select("thead .indicator-meta").eachText());
        var blendedSectors = updatedAllocation.selectFirst("table[aria-labelledby=allocation-sectors]");
        assertNotNull(blendedSectors);
        assertEquals("Information Technology Unavailable 28.11% Unavailable",
                blendedSectors.selectFirst("tbody tr").text());
        assertEquals("Example with €1,000", updatedAllocation.selectFirst("#allocation-example").text());
        assertTrue(updatedAllocation.select("li").eachText().getFirst().contains("€1.22"));
        assertTrue(updatedAllocation.select("li").eachText().getLast().contains("€64"));

        assertEquals(List.of("2 holdings checked as of Nov 30, 2026.", "2 holdings checked as of Dec 21, 2026."),
                holdings.select("thead .indicator-meta").eachText());
        var returnRows = Jsoup.parse(page).select("table[aria-labelledby=comparison-returns] tbody tr");
        assertEquals(3, returnRows.size());
        assertEquals(List.of("+10.00%", "-10.00%", "0.00%"),
                returnRows.first().select(".comparison-price-return").eachText());
        var drawdowns = returnRows.first().select("td").eachText();
        assertEquals("+10.00% Maximum drawdown: 0.00%", drawdowns.get(0));
        assertEquals("-10.00% Maximum drawdown: -10.00% Peak close: Oct 29, 2026. Low close: Nov 30, 2026.",
                drawdowns.get(1));
        assertEquals("0.00% Maximum drawdown: 0.00%", drawdowns.get(2));
        var updatedReturns = Jsoup.parse(updatedPage).selectFirst("table[aria-labelledby=comparison-returns]");
        assertNotNull(updatedReturns);
        assertEquals("60% / 40% mix", updatedReturns.select("thead th").last().text());
        assertEquals(List.of("+10.00%", "-10.00%", "+2.00%"),
                updatedReturns.select("tbody tr").first().select(".comparison-price-return").eachText());
        assertEquals("1 month From Oct 29, 2026", returnRows.first().selectFirst("th").text());
        assertEquals("Insufficient shared price history for this period.", returnRows.get(2).selectFirst("td").text());
        assertEquals(List.of("EUNL.XETRA · EUR", "IWDA.AS · EUR"),
                Jsoup.parse(page).select("#right-listing option").eachText());
        mvc.perform(post(path + "/listings").session(session).param("left", "0").param("right", "1"))
                .andExpect(redirectedUrl(path));
        var selectedPage = mvc.perform(get(path).session(session))
                .andExpect(content().string(containsString("+5.00%")))
                .andReturn().getResponse().getContentAsString();

        mvc.perform(get(path).session(session).param("lang", "es-ES"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Comparar ETFs")))
                .andExpect(content().string(containsString("Ejemplo con 1.000 €")))
                .andExpect(content().string(containsString("1,22 €")))
                .andExpect(content().string(containsString("64 €")))
                .andExpect(content().string(containsString("No disponible")));
        verify(reader).read(SOURCE.toString());
        verify(isharesReader).read(right.toString());

        mvc.perform(post(path).session(session).param("leftUrl", SOURCE.toString())
                        .param("rightUrl", "https://example.com/"))
                .andExpect(redirectedUrl(path));
        mvc.perform(get(path).session(session))
                .andExpect(content().string(containsString("Both URLs must be supported ETF product pages.")));
        verify(reader).read(SOURCE.toString());

        var shareLink = Jsoup.parse(selectedPage).selectFirst("#comparison-share-link");
        assertNotNull(shareLink);
        var shared = mvc.perform(get(URI.create(shareLink.attr("href"))))
                .andExpect(redirectedUrl(path)).andReturn();
        var sharedSession = (MockHttpSession) shared.getRequest().getSession(false);
        assertNotNull(sharedSession);
        mvc.perform(get(path).session(sharedSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("First fund")))
                .andExpect(content().string(containsString("Second fund")))
                .andExpect(content().string(containsString("+5.00%")));

        var legacy = mvc.perform(get(path).param("leftUrl", SOURCE.toString()).param("rightUrl", right.toString()))
                .andExpect(redirectedUrl(path)).andReturn();
        mvc.perform(get(path).session((MockHttpSession) legacy.getRequest().getSession(false)))
                .andExpect(content().string(containsString("-10.00%")));

        var unavailable = mvc.perform(get(path).param("leftUrl", SOURCE.toString())
                        .param("rightUrl", right.toString()).param("rightListing", "MISSING.XETRA"))
                .andExpect(redirectedUrl(path)).andReturn();
        mvc.perform(get(path).session((MockHttpSession) unavailable.getRequest().getSession(false)))
                .andExpect(content().string(containsString("A listing from the shared link is unavailable here.")))
                .andExpect(content().string(containsString("-10.00%")));
    }

    private static EtfFactsheet comparisonFund(URI source, String name, Optional<String> benchmark) {
        return new EtfFactsheet(source, name, "IE00B4L5Y983", benchmark, Optional.of(new BigDecimal("0.002")),
                Distribution.ACCUMULATING, EtfFactsheet.Replication.PHYSICAL, Optional.of("USD"), List.of(),
                EtfFactsheet.CurrencyHedge.UNKNOWN,
                Optional.of(new EtfFactsheet.HoldingsSnapshot(LocalDate.of(2026, 11, 30), List.of(
                        new EtfFactsheet.Holding("Example", new BigDecimal("0.06")),
                        new EtfFactsheet.Holding("Separate Class A", new BigDecimal("0.02"))))),
                Optional.of(new EtfFactsheet.CountryAllocation(LocalDate.of(2026, 11, 30), List.of(
                        new EtfFactsheet.CountryWeight("Vereinigte Staaten von Amerika", BigDecimal.ONE),
                        new EtfFactsheet.CountryWeight("Japan", BigDecimal.ZERO)))),
                Optional.empty(), List.of());
    }
}
