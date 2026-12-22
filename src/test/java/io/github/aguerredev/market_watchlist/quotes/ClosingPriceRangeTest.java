package io.github.aguerredev.market_watchlist.quotes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClosingPriceRangeTest {

    private static final LocalDate LATEST_DATE = LocalDate.of(2026, 12, 18);

    @Test
    void includesTheCutoffAndIgnoresClosesBeforeIt() {
        var cutoff = LATEST_DATE.minusWeeks(52);
        var range = ClosingPriceRange.fromChronologicalHistory(List.of(
                close(cutoff.minusDays(1), "250"),
                close(cutoff, "100"),
                close(LATEST_DATE.minusDays(1), "200"),
                close(LATEST_DATE, "125")));

        assertEquals(new BigDecimal("100"), range.low());
        assertEquals(new BigDecimal("200"), range.high());
        assertEquals(cutoff, range.firstCloseDate());
        assertEquals(LATEST_DATE, range.lastCloseDate());
        assertEquals(new BigDecimal("0.25"), range.position().orElseThrow());
        assertFalse(range.partialHistory());
    }

    @Test
    void reportsPartialHistoryAndPlacesTheHighestCloseAtTheEndOfTheRange() {
        var firstDate = LATEST_DATE.minusWeeks(5);
        var range = ClosingPriceRange.fromChronologicalHistory(List.of(
                close(firstDate, "100"),
                close(LATEST_DATE, "120")));

        assertEquals(firstDate, range.firstCloseDate());
        assertEquals(BigDecimal.ONE, range.position().orElseThrow());
        assertTrue(range.partialHistory());
    }

    @Test
    void omitsThePositionWhenAllClosingPricesMatch() {
        var range = ClosingPriceRange.fromChronologicalHistory(List.of(
                close(LATEST_DATE.minusDays(1), "125"),
                close(LATEST_DATE, "125.00")));

        assertEquals(0, range.low().compareTo(range.high()));
        assertTrue(range.position().isEmpty());
    }

    @Test
    void requiresAtLeastOneClose() {
        assertThrows(IllegalArgumentException.class,
                () -> ClosingPriceRange.fromChronologicalHistory(List.of()));
    }

    private static ClosingPrice close(LocalDate date, String price) {
        return new ClosingPrice(date, new BigDecimal(price));
    }
}
