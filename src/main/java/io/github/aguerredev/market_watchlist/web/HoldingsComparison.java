package io.github.aguerredev.market_watchlist.web;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet.Holding;
import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet.HoldingsSnapshot;

final class HoldingsComparison {

    private static final Pattern NAME_SUFFIX = Pattern.compile(
            " (?:inc(?:orporated)?|corp(?:oration)?|plc|ltd|limited)\\.?$");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private HoldingsComparison() {}

    static View of(HoldingsSnapshot left, HoldingsSnapshot right, Locale locale) {
        var dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale);
        var leftList = summary(left, dates);
        var rightList = summary(right, dates);
        if (leftList == null || rightList == null) {
            return new View(leftList, rightList, List.of());
        }

        var percent = NumberFormat.getPercentInstance(locale);
        percent.setMaximumFractionDigits(2);
        var leftNames = byName(left);
        var rightNames = byName(right);
        var rows = left.positions().stream()
                .filter(position -> isUniqueMatch(nameKey(position), leftNames, rightNames))
                .map(position -> {
                    var rightWeight = rightNames.get(nameKey(position)).getFirst().weight();
                    return new Row(position.name(), percent.format(position.weight()), percent.format(rightWeight),
                            position.weight(), rightWeight);
                })
                .toList();
        return new View(leftList, rightList, rows);
    }

    private static boolean isUniqueMatch(String key, Map<String, List<Holding>> left, Map<String, List<Holding>> right) {
        return !key.isBlank() && left.get(key).size() == 1 && right.getOrDefault(key, List.of()).size() == 1;
    }

    private static Map<String, List<Holding>> byName(HoldingsSnapshot snapshot) {
        return snapshot.positions().stream().collect(Collectors.groupingBy(HoldingsComparison::nameKey));
    }

    private static String nameKey(Holding holding) {
        var normalized = WHITESPACE.matcher(holding.name().strip().toLowerCase(Locale.ROOT)).replaceAll(" ");
        return NAME_SUFFIX.matcher(normalized).replaceFirst("");
    }

    private static Snapshot summary(HoldingsSnapshot holdings, DateTimeFormatter dates) {
        return holdings == null || holdings.positions().isEmpty() ? null
                : new Snapshot(holdings.positions().size(), dates.format(holdings.asOf()));
    }

    public record Snapshot(int count, String date) {}

    public record Row(String name, String left, String right, BigDecimal leftWeight, BigDecimal rightWeight) {}

    public record View(Snapshot left, Snapshot right, List<Row> rows) {}
}
