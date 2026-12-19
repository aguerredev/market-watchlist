package io.github.aguerredev.market_watchlist.quotes;

import java.math.BigDecimal;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MovingAverageTrendTest {

    private static final BigDecimal CURRENT_AVERAGE = new BigDecimal("100.00");

    @ParameterizedTest
    @CsvSource({
            "102.00, 99.00, BULLISH",
            "102.00, 101.00, MIXED",
            "102.00, 100.00, NEUTRAL",
            "98.00, 99.00, MIXED",
            "98.00, 101.00, BEARISH",
            "98.00, 100.00, NEUTRAL",
            "100.00, 99.00, NEUTRAL",
            "100.00, 101.00, NEUTRAL",
            "100.00, 100.00, NEUTRAL"
    })
    void combinesPricePositionAndAverageDirection(
            String latestClose, String previousAverage, MovingAverageTrend expectedTrend) {
        var trend = MovingAverageTrend.assess(
                new BigDecimal(latestClose),
                CURRENT_AVERAGE,
                new BigDecimal(previousAverage));

        assertEquals(expectedTrend, trend);
    }
}