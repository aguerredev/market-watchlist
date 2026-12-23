package io.github.aguerredev.market_watchlist.factsheets;

import java.math.BigDecimal;
import java.net.URI;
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
