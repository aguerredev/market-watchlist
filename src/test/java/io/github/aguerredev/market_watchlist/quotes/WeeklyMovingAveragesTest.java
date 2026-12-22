package io.github.aguerredev.market_watchlist.quotes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WeeklyMovingAveragesTest {

    private static final LocalDate CURRENT_MONDAY = LocalDate.of(2026, 12, 14);

    @Test
    void calculatesBothWindowsAndTheirPreviousValues() {
        var readings = WeeklyMovingAverages.calculate(history(41), CURRENT_MONDAY);
        var tenWeeks = readings.getFirst();
        var fortyWeeks = readings.getLast();

        assertEquals(10, tenWeeks.period());
        assertEquals(40, fortyWeeks.period());
        assertValue("36.5", tenWeeks.current().orElseThrow());
        assertValue("35.5", tenWeeks.previous().orElseThrow());
        assertValue("21.5", fortyWeeks.current().orElseThrow());
        assertValue("20.5", fortyWeeks.previous().orElseThrow());
    }

    @Test
    void usesThursdayWhenFridayIsMissingAndExcludesTheCurrentWeek() {
        var closes = new ArrayList<>(history(9));
        closes.replaceAll(close -> new ClosingPrice(close.date().minusWeeks(1), close.price()));
        var thursday = CURRENT_MONDAY.minusDays(4);
        closes.addFirst(new ClosingPrice(thursday, new BigDecimal("10")));
        closes.add(new ClosingPrice(thursday.minusDays(1), new BigDecimal("900")));
        closes.add(new ClosingPrice(CURRENT_MONDAY, new BigDecimal("999")));

        var tenWeeks = WeeklyMovingAverages.calculate(closes, CURRENT_MONDAY.plusDays(2)).getFirst();

        assertEquals(thursday, tenWeeks.lastCloseDate().orElseThrow());
        assertEquals(10, tenWeeks.availableWeeks());
        assertValue("5.5", tenWeeks.current().orElseThrow());
        assertTrue(tenWeeks.previous().isEmpty());
    }

    @Test
    void anEntireMissingWeekInterruptsTheWindow() {
        var closes = new ArrayList<>(history(41));
        closes.remove(closes.size() - 3);

        for (var reading : WeeklyMovingAverages.calculate(closes, CURRENT_MONDAY)) {
            assertEquals(2, reading.availableWeeks());
            assertTrue(reading.current().isEmpty());
            assertTrue(reading.previous().isEmpty());
        }
    }

    @Test
    void fortyCompletedWeeksGiveAnAverageWithoutItsPreviousValue() {
        var fortyWeeks = WeeklyMovingAverages.calculate(history(40), CURRENT_MONDAY).getLast();

        assertValue("20.5", fortyWeeks.current().orElseThrow());
        assertTrue(fortyWeeks.previous().isEmpty());
    }

    @Test
    void plotsOnlyCompletedWeekValuesAndCarriesThemIntoTheCurrentWeek() {
        var closes = new ArrayList<>(history(41));
        var lastFriday = CURRENT_MONDAY.minusDays(3);
        closes.add(40, new ClosingPrice(lastFriday.minusDays(1), new BigDecimal("900")));
        closes.add(new ClosingPrice(CURRENT_MONDAY, new BigDecimal("999")));

        var overlays = WeeklyMovingAverages.chartOverlays(closes, CURRENT_MONDAY.plusDays(2));

        assertNull(overlays.get(10).get(8));
        assertNull(overlays.get(40).get(38));
        assertValue("35.5", overlays.get(10).get(40));
        assertValue("36.5", overlays.get(10).get(41));
        assertValue("36.5", overlays.get(10).getLast());
        assertValue("20.5", overlays.get(40).get(40));
        assertValue("21.5", overlays.get(40).getLast());
    }

    @Test
    void leavesAGapAfterAMissingWeekAndOmitsUnavailableOverlayPeriods() {
        var closes = new ArrayList<>(history(22));
        closes.remove(10);
        var overlays = WeeklyMovingAverages.chartOverlays(closes, CURRENT_MONDAY);

        assertEquals(Set.of(10), overlays.keySet());
        assertValue("5.5", overlays.get(10).get(9));
        assertNull(overlays.get(10).get(10));
        assertNull(overlays.get(10).get(18));
        assertValue("16.5", overlays.get(10).get(19));
    }

    private static List<ClosingPrice> history(int weeks) {
        return IntStream.rangeClosed(1, weeks)
                .mapToObj(index -> new ClosingPrice(
                        CURRENT_MONDAY.minusDays(3).minusWeeks(weeks - index),
                        BigDecimal.valueOf(index)))
                .toList();
    }

    private static void assertValue(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }
}
