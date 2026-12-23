package io.github.aguerredev.market_watchlist.vanguard;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import io.github.aguerredev.market_watchlist.quotes.ClosingPrice;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VanguardQuoteReaderTest {

    private static final URI SOURCE = URI.create(
            "https://global.vanguard.com/de-de/investment-products/etf/equities/9694/sp-500-ucits-etf-usd-accumulating");

    @Test
    void readsMarketPricesInChronologicalOrderUsingThePublishedCurrency() {
        var document = Jsoup.parse("""
                <h1 class="h-xxxl">Sample ETF</h1>
                <section>
                  <europe-core-graph-header><h5>Historische Kurse</h5></europe-core-graph-header>
                  <table>
                    <thead><tr><th>Daten</th><th>NAV (USD)</th><th>Marktpreis (EUR)</th></tr></thead>
                    <tbody>
                      <tr><th>22. Dez. 2026</th><td>141,8489 $</td><td>1.132,2550 &euro;</td></tr>
                      <tr><th>21. Dez. 2026</th><td>142,4511 $</td><td>132,8950 &euro;</td></tr>
                    </tbody>
                  </table>
                </section>
                """);

        var history = VanguardQuoteReader.parse(SOURCE, document).orElseThrow();

        assertEquals("EUR", history.currency().getCurrencyCode());
        assertEquals(List.of(
                new ClosingPrice(LocalDate.of(2026, 12, 21), new BigDecimal("132.8950")),
                new ClosingPrice(LocalDate.of(2026, 12, 22), new BigDecimal("1132.2550"))), history.closes());
    }

    @Test
    void ignoresNavOnlyTables() {
        var document = Jsoup.parse("""
                <h1 class="h-xxxl">Sample ETF</h1>
                <section>
                  <europe-core-graph-header><h5>Historical prices</h5></europe-core-graph-header>
                  <table>
                    <thead><tr><th>Date</th><th>NAV (USD)</th></tr></thead>
                    <tbody><tr><th>22 Dec 2026</th><td>US$141.8489</td></tr></tbody>
                  </table>
                </section>
                """);

        assertTrue(VanguardQuoteReader.parse(SOURCE, document).isEmpty());
    }
}
