package io.github.aguerredev.market_watchlist.web;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet.CountryAllocation;

final class GeographicComparison {

    static final int DISPLAY_LIMIT = 5;
    private static final Set<String> AGGREGATES = Set.of("other", "ander", "andere", "otros");
    private static final Map<String, String> COUNTRY_CODES = countryCodes();

    private GeographicComparison() {}

    static List<Row> rows(CountryAllocation left, CountryAllocation right, Locale locale) {
        var leftWeights = byCountry(left);
        var rightWeights = byCountry(right);
        var format = NumberFormat.getPercentInstance(locale);
        format.setMaximumFractionDigits(2);
        return Stream.concat(largest(leftWeights), largest(rightWeights))
                .distinct()
                .sorted(Comparator.comparing((String key) -> weight(leftWeights, key).max(weight(rightWeights, key)))
                        .reversed().thenComparing(Comparator.naturalOrder()))
                .map(key -> new Row(displayName(key, leftWeights, rightWeights, locale),
                        formatted(leftWeights.get(key), format), formatted(rightWeights.get(key), format)))
                .toList();
    }

    private static Map<String, Weight> byCountry(CountryAllocation allocation) {
        var weights = new LinkedHashMap<String, Weight>();
        if (allocation != null) {
            for (var entry : allocation.countries()) {
                var name = normalize(entry.country());
                if (!AGGREGATES.contains(name)) {
                    var key = COUNTRY_CODES.getOrDefault(name, name);
                    weights.putIfAbsent(key, new Weight(entry.country(), entry.weight()));
                }
            }
        }
        return weights;
    }

    private static Stream<String> largest(Map<String, Weight> weights) {
        return weights.entrySet().stream().filter(entry -> entry.getValue().value().signum() > 0)
                .sorted(Map.Entry.<String, Weight>comparingByValue(Comparator.comparing(Weight::value)).reversed())
                .limit(DISPLAY_LIMIT).map(Map.Entry::getKey);
    }

    private static BigDecimal weight(Map<String, Weight> weights, String key) {
        var value = weights.get(key);
        return value == null ? BigDecimal.ZERO : value.value();
    }

    private static String displayName(String key, Map<String, Weight> left, Map<String, Weight> right, Locale locale) {
        if (key.length() == 2 && key.equals(key.toUpperCase(Locale.ROOT))) {
            return new Locale.Builder().setRegion(key).build().getDisplayCountry(locale);
        }
        return (left.containsKey(key) ? left.get(key) : right.get(key)).name();
    }

    private static String formatted(Weight weight, NumberFormat format) {
        return weight == null ? null : format.format(weight.value());
    }

    private static Map<String, String> countryCodes() {
        var codes = new HashMap<String, String>();
        for (var code : Locale.getISOCountries()) {
            var country = new Locale.Builder().setRegion(code).build();
            for (var language : List.of(Locale.ENGLISH, Locale.GERMAN, Locale.of("es"))) {
                codes.putIfAbsent(normalize(country.getDisplayCountry(language)), code);
            }
        }
        codes.put("united states of america", "US");
        codes.put("vereinigte staaten von amerika", "US");
        codes.put("usa", "US");
        return Map.copyOf(codes);
    }

    private static String normalize(String name) {
        return name.strip().toLowerCase(Locale.ROOT);
    }

    private record Weight(String name, BigDecimal value) {}

    public record Row(String country, String left, String right) {}
}
