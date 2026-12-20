package io.github.aguerredev.market_watchlist.quotes;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.TreeMap;

public final class WeeklyMovingAverages {

    private static final List<Integer> PERIODS = List.of(10, 40);

    private WeeklyMovingAverages() {
    }

    public static List<Reading> calculate(List<ClosingPrice> dailyHistory, LocalDate today) {
        var currentWeek = weekStart(today);
        NavigableMap<LocalDate, ClosingPrice> weeklyCloses = new TreeMap<>();

        for (var close : dailyHistory) {
            var week = weekStart(close.date());
            if (week.isBefore(currentWeek)) {
                weeklyCloses.merge(week, close,
                        (existing, incoming) -> incoming.date().isAfter(existing.date())
                                ? incoming : existing);
            }
        }

        var newest = weeklyCloses.lastEntry();
        var recentPrices = new ArrayList<BigDecimal>();
        if (newest != null) {
            for (var week = newest.getKey(); weeklyCloses.containsKey(week); week = week.minusWeeks(1)) {
                recentPrices.add(weeklyCloses.get(week).price());
            }
        }

        var chronologicalPrices = recentPrices.reversed();
        var lastCloseDate = Optional.ofNullable(newest).map(entry -> entry.getValue().date());
        return PERIODS.stream()
                .map(period -> calculateReading(chronologicalPrices, period, lastCloseDate))
                .toList();
    }

    private static Reading calculateReading(
            List<BigDecimal> prices, int period, Optional<LocalDate> lastCloseDate) {
        int availableWeeks = prices.size();
        var current = availableWeeks >= period
                ? Optional.of(MovingAverage.calculate(prices, period))
                : Optional.<BigDecimal>empty();
        var previous = availableWeeks > period
                ? Optional.of(MovingAverage.calculate(prices.subList(0, availableWeeks - 1), period))
                : Optional.<BigDecimal>empty();

        return new Reading(period, availableWeeks, lastCloseDate, current, previous);
    }

    private static LocalDate weekStart(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    public record Reading(
            int period,
            int availableWeeks,
            Optional<LocalDate> lastCloseDate,
            Optional<BigDecimal> current,
            Optional<BigDecimal> previous) {
    }
}
