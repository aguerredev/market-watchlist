package io.github.aguerredev.market_watchlist.factsheets;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

public record EtfFactsheet(
        URI source,
        String name,
        String isin,
        Optional<String> benchmark,
        Optional<BigDecimal> ongoingCharge,
        Distribution distribution,
        Replication replication,
        Optional<String> baseCurrency,
        List<String> tradingCurrencies,
        CurrencyHedge currencyHedge,
        Optional<HoldingsConcentration> holdingsConcentration,
        Optional<CountryAllocation> countryAllocation,
        Optional<SectorAllocation> sectorAllocation,
        List<Listing> listings) {

    public EtfFactsheet {
        listings = List.copyOf(listings);
    }

    private static final Pattern SP_500 = Pattern.compile(
            "^s\\s*&\\s*p\\s*500(?: (?:net |gross )?total return| price return)?$");
    private static final Pattern NET_TOTAL_RETURN = Pattern.compile("\\bnet total return\\b");

    public boolean tracksSp500() {
        return SP_500.matcher(normalizedBenchmark()).find();
    }

    public boolean usesNetTotalReturn() {
        return NET_TOTAL_RETURN.matcher(normalizedBenchmark()).find();
    }

    private String normalizedBenchmark() {
        return benchmark.map(value -> Normalizer.normalize(
                        value.replace("\u00ae", "").replace("\u2122", ""), Normalizer.Form.NFKC)
                        .replaceAll("\\s+", " ")
                        .strip()
                        .toLowerCase(Locale.ROOT))
                .orElse("");
    }

    public record HoldingsConcentration(int positionCount, BigDecimal weight, LocalDate asOf) {}

    public record CountryAllocation(LocalDate asOf, List<CountryWeight> countries) {
        public CountryAllocation {
            countries = List.copyOf(countries);
        }
    }

    public record CountryWeight(String country, BigDecimal weight) {}

    public record SectorAllocation(LocalDate asOf, List<SectorWeight> sectors) {
        public SectorAllocation {
            sectors = List.copyOf(sectors);
        }
    }

    public record SectorWeight(String sector, BigDecimal weight) {}

    public record Listing(String ticker, String exchange, String currency) {}

    public enum Replication {
        PHYSICAL,
        SYNTHETIC,
        UNKNOWN
    }

    public enum CurrencyHedge {
        HEDGED,
        UNHEDGED,
        UNKNOWN
    }

    public enum Distribution {
        ACCUMULATING,
        DISTRIBUTING,
        UNKNOWN
    }
}
