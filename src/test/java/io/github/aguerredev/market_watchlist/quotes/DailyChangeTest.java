package io.github.aguerredev.market_watchlist.quotes;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DailyChangeTest {

    private static final BigDecimal PREVIOUS_CLOSE = new BigDecimal("100.00");

    @Test
    void returnsAPositiveChangeWhenThePriceRises() {
        var result = DailyChange.calculate(PREVIOUS_CLOSE, new BigDecimal("102.50"));

        assertEquals(0, new BigDecimal("0.025").compareTo(result));
    }

    @Test
    void returnsANegativeChangeWhenThePriceFalls() {
        var result = DailyChange.calculate(PREVIOUS_CLOSE, new BigDecimal("97.50"));

        assertEquals(0, new BigDecimal("-0.025").compareTo(result));
    }

    @Test
    void returnsZeroWhenThePriceStaysTheSame() {
        var result = DailyChange.calculate(PREVIOUS_CLOSE, PREVIOUS_CLOSE);

        assertEquals(0, BigDecimal.ZERO.compareTo(result));
    }

    @Test
    void rejectsAZeroPreviousClose() {
        assertThrows(IllegalArgumentException.class,
                () -> DailyChange.calculate(BigDecimal.ZERO, PREVIOUS_CLOSE));
    }
}