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
import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet.SectorAllocation;

final class AllocationComparison {

    static final int DISPLAY_LIMIT = 5;
    private static final int CONCENTRATION_SECTOR_COUNT = 3;
    private static final Set<String> AGGREGATES = Set.of("other", "ander", "andere", "otros");
    private static final Map<String, String> COUNTRY_CODES = countryCodes();

    private AllocationComparison() {}

    static List<Row> countries(CountryAllocation left, CountryAllocation right, BigDecimal leftShare, Locale locale) {
        return rows(byCountry(left), byCountry(right), leftShare, locale, true);
    }

    static List<Row> sectors(SectorAllocation left, SectorAllocation right, BigDecimal leftShare, Locale locale) {
        return rows(bySector(left), bySector(right), leftShare, locale, false);
    }

    static SectorConcentration sectorConcentration(SectorAllocation allocation, Locale locale) {
        var weights = bySector(allocation);
        var leaders = largest(weights, CONCENTRATION_SECTOR_COUNT).map(weights::get).toList();
        if (leaders.size() < CONCENTRATION_SECTOR_COUNT) {
            return null;
        }
        var format = percentFormat(locale);
        var largest = leaders.getFirst();
        var total = leaders.stream().map(Weight::value).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new SectorConcentration(largest.name(), formatted(largest, format), format.format(total));
    }

    private static NumberFormat percentFormat(Locale locale) {
        var format = NumberFormat.getPercentInstance(locale);
        format.setMaximumFractionDigits(2);
        return format;
    }

    private static List<Row> rows(Map<String, Weight> leftWeights, Map<String, Weight> rightWeights,
            BigDecimal leftShare, Locale locale, boolean localizeCountries) {
        var format = percentFormat(locale);
        return Stream.concat(largest(leftWeights, DISPLAY_LIMIT), largest(rightWeights, DISPLAY_LIMIT))
                .distinct()
                .sorted(Comparator.comparing((String key) -> weight(leftWeights, key).max(weight(rightWeights, key)))
                        .reversed().thenComparing(Comparator.naturalOrder()))
                .map(key -> {
                    var left = leftWeights.get(key);
                    var right = rightWeights.get(key);
                    var blended = left == null || right == null ? null
                            : format.format(EtfAllocationView.weighted(left.value(), right.value(), leftShare));
                    return new Row(displayName(key, leftWeights, rightWeights, locale, localizeCountries),
                            formatted(left, format), formatted(right, format), blended);
                })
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

    private static Map<String, Weight> bySector(SectorAllocation allocation) {
        var weights = new LinkedHashMap<String, Weight>();
        if (allocation != null) {
            for (var entry : allocation.sectors()) {
                var name = normalize(entry.sector());
                if (!AGGREGATES.contains(name)) {
                    weights.putIfAbsent(name, new Weight(entry.sector(), entry.weight()));
                }
            }
        }
        return weights;
    }

    private static Stream<String> largest(Map<String, Weight> weights, int limit) {
        return weights.entrySet().stream().filter(entry -> entry.getValue().value().signum() > 0)
                .sorted(Map.Entry.<String, Weight>comparingByValue(Comparator.comparing(Weight::value)).reversed())
                .limit(limit).map(Map.Entry::getKey);
    }

    private static BigDecimal weight(Map<String, Weight> weights, String key) {
        var value = weights.get(key);
        return value == null ? BigDecimal.ZERO : value.value();
    }

    private static String displayName(String key, Map<String, Weight> left, Map<String, Weight> right, Locale locale,
            boolean localizeCountries) {
        if (localizeCountries && key.length() == 2 && key.equals(key.toUpperCase(Locale.ROOT))) {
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

    public record SectorConcentration(String sector, String weight, String topThreeWeight) {}

    public record Row(String label, String left, String right, String blended) {}
}
