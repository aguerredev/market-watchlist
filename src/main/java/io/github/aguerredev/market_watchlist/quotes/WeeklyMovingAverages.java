package io.github.aguerredev.market_watchlist.quotes;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.TreeMap;

public final class WeeklyMovingAverages {

    private static final List<Integer> PERIODS = List.of(10, 40);

    private WeeklyMovingAverages() {
    }

    public static List<Reading> calculate(List<ClosingPrice> dailyHistory, LocalDate today) {
        var weeklyCloses = completedWeeklyCloses(dailyHistory, today);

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

    public static Map<Integer, List<BigDecimal>> chartOverlays(
            List<ClosingPrice> dailyHistory, LocalDate today) {
        var weeklyCloses = completedWeeklyCloses(dailyHistory, today);
        Map<Integer, List<BigDecimal>> overlays = new LinkedHashMap<>();

        for (int period : PERIODS) {
            var averages = averagesByWeek(weeklyCloses, period);
            if (!averages.isEmpty()) {
                var values = dailyHistory.stream()
                        .map(close -> {
                            var week = weekStart(close.date());
                            var weeklyClose = weeklyCloses.get(week);
                            var referenceWeek = weeklyClose != null && close.date().equals(weeklyClose.date())
                                    ? week : week.minusWeeks(1);
                            return averages.get(referenceWeek);
                        })
                        .toList();
                overlays.put(period, values);
            }
        }

        return overlays;
    }

    private static Map<LocalDate, BigDecimal> averagesByWeek(
            NavigableMap<LocalDate, ClosingPrice> weeklyCloses, int period) {
        Map<LocalDate, BigDecimal> averages = new HashMap<>();
        var prices = new ArrayList<BigDecimal>(period);
        LocalDate previousWeek = null;

        for (var entry : weeklyCloses.entrySet()) {
            var week = entry.getKey();
            if (previousWeek != null && !week.equals(previousWeek.plusWeeks(1))) {
                prices.clear();
            }
            if (prices.size() == period) {
                prices.removeFirst();
            }
            prices.add(entry.getValue().price());
            if (prices.size() == period) {
                averages.put(week, MovingAverage.calculate(prices, period));
            }
            previousWeek = week;
        }

        return averages;
    }

    private static NavigableMap<LocalDate, ClosingPrice> completedWeeklyCloses(
            List<ClosingPrice> dailyHistory, LocalDate today) {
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

        return weeklyCloses;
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
