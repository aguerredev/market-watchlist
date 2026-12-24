package io.github.aguerredev.market_watchlist.factsheets;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import io.github.aguerredev.market_watchlist.vanguard.VanguardProductPage;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VanguardFactsheetReaderTest {

    private static final URI UK_PRODUCT = URI.create(
            "https://www.vanguard.co.uk/professional/product/etf/equity/9694/IE00BFMXXD54");
    private static final URI DE_PRODUCT = URI.create(
            "https://global.vanguard.com/de-de/investment-products/etf/equities/9694/sp-500-ucits-etf-accumulating");

    @Test
    void keepsOnlyTheValidatedProductUrl() {
        assertEquals(UK_PRODUCT, VanguardProductPage.supportedSource(UK_PRODUCT + "?tracking=1#about"));
        assertEquals(DE_PRODUCT, VanguardProductPage.supportedSource(DE_PRODUCT.toString()));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://www.vanguard.co.uk/professional/product/etf/equity/9694/IE00BFMXXD54",
            "https://example.com/professional/product/etf/equity/9694/IE00BFMXXD54",
            "https://www.vanguard.co.uk:8443/professional/product/etf/equity/9694/IE00BFMXXD54",
            "https://www.vanguard.co.uk/professional/",
            "https://www.vanguard.co.uk/professional/product/etf/equity/9694/%2e%2e"
    })
    void rejectsUnsupportedUrlsBeforeFetching(String url) {
        assertThrows(IllegalArgumentException.class, () -> VanguardProductPage.supportedSource(url));
    }

    @Test
    void readsTheGermanVuaaMarkupAndNormalizesItsCharge() throws IOException {
        var document = Jsoup.parse("""
                <meta name="isin" content="IE00BFMXXD54">
                <h1 class="h-xxxl">S&amp;P 500 UCITS ETF - (USD) Accumulating (VUAA)</h1>
                <div data-search-id="ocf">0,07&nbsp;%</div>
                <div class="lead">Vergleichsindex</div>
                <div class="title">S&amp;P 500 Net Total Return</div>
                <div class="lead">Anlagemethode</div>
                <div class="title">Physisch</div>
                <p><b>W&auml;hrungen:</b> EUR, USD, EUR </p>
                <p><b>Basisw&auml;hrung:</b><span data-search-id="fund-currency">USD</span></p>
                <section>
                  <europe-core-graph-header>
                    <h5>Marktallokation</h5>
                    <p class="as-of-date">Per 31. Okt. 2026</p>
                  </europe-core-graph-header>
                  <table>
                    <thead><tr><th>Land</th><th>Region</th><th>Vergleichsindex</th><th>Fonds</th></tr></thead>
                    <tbody>
                      <tr><th scope="row">Japan</th><td>Asien</td><td>30,00 %</td><td>19,50 %</td></tr>
                      <tr><th scope="row">USA</th><td>Nordamerika</td><td>70,00 %</td><td>80,50 %</td></tr>
                      <tr><th scope="row">Andere</th><td>Andere</td><td>–</td><td>0,00 %</td></tr>
                    </tbody>
                  </table>
                </section>
                <section>
                  <europe-core-graph-header>
                    <h5>Aufschl&uuml;sselung der Positionen</h5>
                    <p class="as-of-date">Per 30. Nov. 2026</p>
                  </europe-core-graph-header>
                  <table>
                    <thead><tr><th>Wertpapiere</th><th>% der Assets</th></tr></thead>
                    <tbody>
                      <tr><th scope="row">First</th><td>12,5&nbsp;%</td></tr>
                      <tr><th scope="row">Second</th><td>5,2&nbsp;%</td></tr>
                    </tbody>
                  </table>
                </section>
                """);

        var factsheet = VanguardFactsheetReader.parse(DE_PRODUCT, document);

        assertEquals("S&P 500 UCITS ETF - (USD) Accumulating (VUAA)", factsheet.name());
        assertEquals("IE00BFMXXD54", factsheet.isin());
        assertEquals("S&P 500 Net Total Return", factsheet.benchmark().orElseThrow());
        assertEquals(new BigDecimal("0.0007"), factsheet.ongoingCharge().orElseThrow());
        assertEquals(EtfFactsheet.Distribution.ACCUMULATING, factsheet.distribution());
        assertEquals(EtfFactsheet.Replication.PHYSICAL, factsheet.replication());
        assertEquals("USD", factsheet.baseCurrency().orElseThrow());
        assertEquals(List.of("EUR", "USD"), factsheet.tradingCurrencies());
        assertEquals(EtfFactsheet.CurrencyHedge.UNKNOWN, factsheet.currencyHedge());
        var concentration = factsheet.holdingsConcentration().orElseThrow();
        assertEquals(2, concentration.positionCount());
        assertEquals(new BigDecimal("0.177"), concentration.weight());
        assertEquals(LocalDate.of(2026, 11, 30), concentration.asOf());
        var allocation = factsheet.countryAllocation().orElseThrow();
        assertEquals(LocalDate.of(2026, 10, 31), allocation.asOf());
        assertEquals(List.of(
                new EtfFactsheet.CountryWeight("Japan", new BigDecimal("0.1950")),
                new EtfFactsheet.CountryWeight("USA", new BigDecimal("0.8050")),
                new EtfFactsheet.CountryWeight("Andere", new BigDecimal("0.0000"))), allocation.countries());
        assertTrue(factsheet.tracksSp500());
        assertTrue(factsheet.usesNetTotalReturn());
    }

    @Test
    void leavesOptionalValuesEmptyWhenTheyAreMissing() throws IOException {
        var document = Jsoup.parse("""
                <meta name="isin" content="IE00BFMXXD54">
                <h1 class="h-xxxl">Sample ETF Distributing</h1>
                """);

        var factsheet = VanguardFactsheetReader.parse(UK_PRODUCT, document);

        assertTrue(factsheet.benchmark().isEmpty());
        assertTrue(factsheet.holdingsConcentration().isEmpty());
        assertTrue(factsheet.countryAllocation().isEmpty());
        assertTrue(factsheet.sectorAllocation().isEmpty());
        assertTrue(factsheet.ongoingCharge().isEmpty());
        assertTrue(factsheet.baseCurrency().isEmpty());
        assertTrue(factsheet.tradingCurrencies().isEmpty());
        assertEquals(EtfFactsheet.Replication.UNKNOWN, factsheet.replication());
        assertEquals(EtfFactsheet.Distribution.DISTRIBUTING, factsheet.distribution());
    }
}
