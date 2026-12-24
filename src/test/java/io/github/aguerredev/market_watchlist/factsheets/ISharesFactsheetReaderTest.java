package io.github.aguerredev.market_watchlist.factsheets;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ISharesFactsheetReaderTest {

    private static final URI SOURCE = URI.create(
            "https://www.ishares.com/uk/individual/en/products/251882/ishares-msci-world-ucits-etf-acc-fund");

    @Test
    void readsDatedEquityPositionsFromThePublicHoldingsComponent() {
        var page = Jsoup.parse("""
                <walrus-render-on-client componentkey="HoldingsTable" componentprops='{
                  "componentId":"holdings", "context":{"productId":"251882"},
                  "initAsOfDates":{"all":"20260921"}, "apiHost":"https://example.com/"
                }'></walrus-render-on-client>
                """);
        var product = URI.create("https://www.ishares.com/uk/individual/en/products/251882/sample");
        var request = ISharesFactsheetReader.holdingsRequest(product, page).orElseThrow();
        assertEquals("www.ishares.com", request.getHost());
        assertTrue(request.getQuery().contains("portfolioId=251882&asOfDate=20260921"));

        var snapshot = ISharesFactsheetReader.parseHoldings("""
                {"componentsByNameMap":{"holdings":{"containersByNameMap":{"all":{"dataPointsByNameMap":{
                  "asOfDate":{"value":20260921},
                  "issueName":{"value":["Second, Inc.","First","Cash"]},
                  "holdingPercent":{"value":[3.25,5.50,9.00]},
                  "assetClass":{"value":["Equity","Equity","Cash"]}
                }}}}}}
                """).orElseThrow();
        assertEquals(LocalDate.of(2026, 9, 21), snapshot.asOf());
        assertEquals(List.of(
                new EtfFactsheet.Holding("First", new BigDecimal("0.0550")),
                new EtfFactsheet.Holding("Second, Inc.", new BigDecimal("0.0325"))), snapshot.positions());
    }

    @Test
    void combinesStructuredFundPropertiesWithTheKeyFactsTable() throws Exception {
        var document = Jsoup.parse("""
                <script type="application/ld+json">
                {"@graph": [
                    {"@type":["InvestmentFund","FinancialProduct"],"@id":"#fund","name":"iShares Core MSCI World UCITS ETF"},
                    {"@type":"WebPageElement","about":{"@id":"#other"},"additionalProperty":[
                      {"name":"Total Expense Ratio","value":"55.25"}
                    ]},
                    {"@type":"WebPageElement","about":{"@id":"#fund"},"additionalProperty":[
                      {"name":"Total Expense Ratio","value":"0.20"},
                      {"name":"Benchmark Index","value":"MSCI World Index (Net)"}
                    ]}
                ]}
                </script>
                <walrus-render-on-client componentprops='{
                  "componentId":"exposureBreakdowns","containersByNameMap":{"geography":{
                    "subContainersByNameMap":{"countries":{"dataPointsByNameMap":{
                      "asOf":{"value":20261222},
                      "type":{"value":["Japan","United States","Cash and/or Derivatives","Other"]},
                      "code":{"value":["JP","US","CASHD_C","OTHR"]},
                      "fund":{"value":[5.64,72.82,0.26,4.05]},
                      "net":{"value":[0,0,0,0]}
                    }}}
                  }}
                }'></walrus-render-on-client>
                <div id="tabpanel-exposureBreakdowns-sector">
                  <div><div>% of Market Value as of</div><div>15/Sept/2026</div></div>
                  <table data-id="exposurebreakdowns-sector-table"><tbody>
                    <tr><td class="colType">Technology</td><td class="colFund">28.11</td></tr>
                    <tr><td class="colType">Financials</td><td class="colFund">15.95</td></tr>
                  </tbody></table>
                </div>
                <table><tbody><tr>
                    <td data-id="keyFundFacts-isin-data">IE00B4L5Y983</td>
                    <td data-id="keyFundFacts-useOfProfitsCode-data">Accumulating</td>
                    <td data-id="keyFundFacts-productStructure-data">Physical</td>
                    <td data-id="keyFundFacts-baseCurrencyCode-data">USD</td>
                </tr></tbody></table>
                <table data-id="listings-table"><tbody><tr>
                    <td class="colExchange">Deutsche Boerse Xetra</td>
                    <td class="colTicker">EUNL</td>
                    <td class="colCurrencyCode">EUR</td>
                </tr></tbody></table>
                """);

        var facts = ISharesFactsheetReader.parse(SOURCE, document);

        assertEquals("iShares Core MSCI World UCITS ETF", facts.name());
        assertEquals("IE00B4L5Y983", facts.isin());
        assertEquals("MSCI World Index (Net)", facts.benchmark().orElseThrow());
        assertEquals(new BigDecimal("0.0020"), facts.ongoingCharge().orElseThrow());
        assertEquals(EtfFactsheet.Distribution.ACCUMULATING, facts.distribution());
        assertEquals(EtfFactsheet.Replication.PHYSICAL, facts.replication());
        assertEquals("USD", facts.baseCurrency().orElseThrow());
        var geography = facts.countryAllocation().orElseThrow();
        assertEquals(LocalDate.of(2026, 12, 22), geography.asOf());
        assertEquals(List.of(new EtfFactsheet.CountryWeight("Japan", new BigDecimal("0.0564")),
                new EtfFactsheet.CountryWeight("United States", new BigDecimal("0.7282"))), geography.countries());
        var allocation = facts.sectorAllocation().orElseThrow();
        assertEquals(LocalDate.of(2026, 9, 15), allocation.asOf());
        assertEquals(List.of(new EtfFactsheet.SectorWeight("Technology", new BigDecimal("0.2811")),
                new EtfFactsheet.SectorWeight("Financials", new BigDecimal("0.1595"))), allocation.sectors());
        assertTrue(facts.tradingCurrencies().isEmpty());
        assertEquals(List.of(new EtfFactsheet.Listing("EUNL", "Deutsche Boerse Xetra", "EUR")),
                facts.listings());
    }

    @Test
    void fallsBackToThePublishedTableWhenStructuredDataIsUnreadable() throws Exception {
        var document = Jsoup.parse("""
                <script type="application/ld+json">{broken</script>
                <h1 class="product-title">Example Distributing ETF</h1>
                <table><tbody><tr>
                    <td data-id="keyFundFacts-isin-data">IE00B4L5Y983</td>
                    <td data-id="keyFundFacts-indexSeriesName-data">Example Index</td>
                    <td data-id="keyFundFacts-emeaMgt-data">0.17%</td>
                    <td data-id="keyFundFacts-useOfProfitsCode-data">Distributing</td>
                </tr></tbody></table>
                """);
        var facts = ISharesFactsheetReader.parse(SOURCE, document);

        assertEquals("Example Index", facts.benchmark().orElseThrow());
        assertEquals(new BigDecimal("0.0017"), facts.ongoingCharge().orElseThrow());
        assertEquals(EtfFactsheet.Distribution.DISTRIBUTING, facts.distribution());
        assertEquals(EtfFactsheet.Replication.UNKNOWN, facts.replication());
        assertTrue(facts.sectorAllocation().isEmpty());
    }

    @Test
    void acceptsOnlyAllowlistedHttpsProductPages() {
        var reader = new ISharesFactsheetReader();
        assertTrue(reader.supports(SOURCE + "?siteEntryPassthrough=true"));
        assertEquals(SOURCE, ISharesFactsheetReader.supportedSource(SOURCE + "?siteEntryPassthrough=true#facts"));
        assertFalse(reader.supports("https://www.ishares.com.evil.example" + SOURCE.getPath()));
        assertFalse(reader.supports("https://user@www.ishares.com" + SOURCE.getPath()));
        assertFalse(reader.supports("https://www.ishares.com:8080" + SOURCE.getPath()));
        assertThrows(IllegalArgumentException.class, () -> ISharesFactsheetReader.supportedSource(
                "https://www.ishares.com/uk/individual/en/products/251882/%2e%2e"));
    }
}
