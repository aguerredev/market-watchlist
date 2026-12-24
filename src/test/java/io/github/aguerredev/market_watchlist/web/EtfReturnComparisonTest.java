package io.github.aguerredev.market_watchlist.web;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.Currency;
import java.util.List;

import io.github.aguerredev.market_watchlist.quotes.ClosingPrice;
import io.github.aguerredev.market_watchlist.quotes.ExternalQuoteHistory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EtfReturnComparisonTest {

    @Test
    void appliesTheInitialMixAtEachPeriodStartAndHoldsPositionsWithoutRebalancing() {
        var august = LocalDate.of(2026, 8, 30);
        var october = LocalDate.of(2026, 10, 30);
        var trough = LocalDate.of(2026, 11, 15);
        var end = LocalDate.of(2026, 11, 30);
        var left = history(close(august, 100), close(october, 200), close(trough, 100), close(end, 100));
        var right = history(close(august, 100), close(october, 100), close(trough, 100), close(end, 200));

        var result = EtfReturnComparison.calculate(left, right, new BigDecimal("0.60"));
        var month = result.periods().getFirst();
        assertEquals(october, month.startDate());
        assertEquals(List.of(100, 70, 110), month.blendedIndex().stream().map(BigDecimal::intValueExact).toList());
        assertEquals(0, new BigDecimal("0.10").compareTo(month.blended().priceReturn()));
        var drawdown = month.blended().drawdown().orElseThrow();
        assertEquals(october, drawdown.peak().date());
        assertEquals(trough, drawdown.trough().date());
        assertEquals(0, new BigDecimal("-0.30").compareTo(drawdown.change()));

        var quarter = result.periods().get(1);
        assertEquals(august, quarter.startDate());
        assertEquals(List.of(100, 160, 100, 140), quarter.blendedIndex().stream().map(BigDecimal::intValueExact).toList());
        assertEquals(0, new BigDecimal("0.40").compareTo(quarter.blended().priceReturn()));
    }

    private static ExternalQuoteHistory history(ClosingPrice... prices) {
        return new ExternalQuoteHistory(URI.create("https://example.com/etf"), "ETF",
                Currency.getInstance("EUR"), List.of(prices), false);
    }

    private static ClosingPrice close(LocalDate date, long price) {
        return new ClosingPrice(date, BigDecimal.valueOf(price));
    }
}
