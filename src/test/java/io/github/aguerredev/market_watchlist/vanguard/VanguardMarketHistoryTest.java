package io.github.aguerredev.market_watchlist.vanguard;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.Currency;
import java.util.List;
import java.util.Optional;

import io.github.aguerredev.market_watchlist.quotes.ClosingPrice;
import io.github.aguerredev.market_watchlist.quotes.ExternalQuoteHistory;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VanguardMarketHistoryTest {

    private static final String FUND = "9694";
    private static final LocalDate DATE = LocalDate.of(2026, 12, 21);
    private static final ExternalQuoteHistory TABLE = new ExternalQuoteHistory(
            URI.create("https://global.vanguard.com/de-de/investment-products/etf/equities/9694/sample"),
            "Sample", Currency.getInstance("EUR"),
            List.of(new ClosingPrice(DATE, new BigDecimal("132.8950")),
                    new ClosingPrice(DATE.plusDays(1), new BigDecimal("132.2550"))), false);

    @Test
    void selectsTheOnlySeriesMatchingTheTableEvenWhenAnotherListingTradesInEuros() {
        var sameCurrency = series("EUR", "132.85", "132.26");
        var wrongCurrency = series("GBP", "132.895", "132.255");
        var match = series("EUR", "132.895", "132.255");

        var history = match(sameCurrency + "," + wrongCurrency + "," + match).orElseThrow();

        assertTrue(history.extendedHistory());
        assertEquals(3, history.closes().size());
        assertEquals(DATE.minusDays(3), history.closes().getFirst().date());
        assertEquals(DATE.plusDays(1), history.closes().getLast().date());
    }

    @Test
    void declinesAmbiguousOrNonMatchingSeries() {
        var one = series("EUR", "132.895", "132.255");
        assertTrue(match(one + "," + one).isEmpty());
        assertTrue(match(series("EUR", "132.895", "132.26")).isEmpty());
    }

    private static Optional<ExternalQuoteHistory> match(String groups) {
        var json = JsonMapper.builder().build().readTree("""
                {"data":{"funds":[{"portId":"9694","pricingDetails":{"marketPrices":{"items":[%s]}}}]}}
                """.formatted(groups));
        return VanguardMarketHistory.match(json, FUND, TABLE);
    }

    private static String series(String currency, String first, String second) {
        return """
                {"items":[
                  {"currencyCode":"%1$s","price":%3$s,"asOfDate":"2026-12-22"},
                  {"currencyCode":"%1$s","price":127.9,"asOfDate":"2026-12-18"},
                  {"currencyCode":"%1$s","price":%2$s,"asOfDate":"2026-12-21"}
                ]}
                """.formatted(currency, first, second);
    }
}
