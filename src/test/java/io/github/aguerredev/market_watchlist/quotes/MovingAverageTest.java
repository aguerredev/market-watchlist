package io.github.aguerredev.market_watchlist.quotes;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MovingAverageTest {

    private static final List<BigDecimal> CLOSING_PRICES = List.of(
            new BigDecimal("80.00"),
            new BigDecimal("90.00"),
            new BigDecimal("99.00"),
            new BigDecimal("100.00"),
            new BigDecimal("101.00")
    );

    @Test
    void averagesOnlyTheLastThreeClosingPrices() {
        var result = MovingAverage.calculate(CLOSING_PRICES, 3);

        assertEquals(0, new BigDecimal("100.00").compareTo(result));
    }

    @Test
    void returnsTheLatestCloseForAOneSessionPeriod() {
        var result = MovingAverage.calculate(CLOSING_PRICES, 1);

        assertEquals(0, new BigDecimal("101.00").compareTo(result));
    }

    @Test
    void rejectsANonPositivePeriod() {
        assertThrows(IllegalArgumentException.class,
                () -> MovingAverage.calculate(CLOSING_PRICES, 0));
    }

    @Test
    void rejectsAPeriodLongerThanTheAvailableHistory() {
        assertThrows(IllegalArgumentException.class,
                () -> MovingAverage.calculate(CLOSING_PRICES, CLOSING_PRICES.size() + 1));
    }
}