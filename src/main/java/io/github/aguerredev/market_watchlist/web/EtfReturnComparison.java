package io.github.aguerredev.market_watchlist.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.TreeMap;

import io.github.aguerredev.market_watchlist.quotes.ClosingPrice;
import io.github.aguerredev.market_watchlist.quotes.DailyChange;
import io.github.aguerredev.market_watchlist.quotes.ExternalQuoteHistory;

record EtfReturnComparison(String currency, LocalDate endDate, List<Period> periods,
        List<SharedClose> closes, String unavailableKey) {

    static EtfReturnComparison calculate(ExternalQuoteHistory left, ExternalQuoteHistory right) {
        if (left == null || right == null) {
            return unavailable("comparison.returns-no-series");
        }
        if (!left.currency().equals(right.currency())) {
            return unavailable("comparison.returns-currency-mismatch");
        }

        var leftPrices = pricesByDate(left.closes());
        var rightPrices = pricesByDate(right.closes());
        leftPrices.keySet().retainAll(rightPrices.keySet());
        if (leftPrices.isEmpty()) {
            return unavailable("comparison.returns-no-common-date");
        }

        var end = leftPrices.lastKey();
        var periods = PriceHistoryView.CHART_RANGES.stream().map(range -> {
            var start = leftPrices.floorKey(end.minusMonths(range.months()));
            return start == null ? new Period(range.key(), null, null, null)
                    : new Period(range.key(), start,
                            DailyChange.calculate(leftPrices.get(start), leftPrices.get(end)),
                            DailyChange.calculate(rightPrices.get(start), rightPrices.get(end)));
        }).toList();
        var closes = leftPrices.entrySet().stream()
                .map(entry -> new SharedClose(entry.getKey(), entry.getValue(), rightPrices.get(entry.getKey())))
                .toList();
        return new EtfReturnComparison(left.currency().getCurrencyCode(), end, periods, closes, null);
    }

    private static EtfReturnComparison unavailable(String key) {
        return new EtfReturnComparison(null, null, List.of(), List.of(), key);
    }

    private static TreeMap<LocalDate, BigDecimal> pricesByDate(List<ClosingPrice> closes) {
        var prices = new TreeMap<LocalDate, BigDecimal>();
        closes.forEach(close -> prices.put(close.date(), close.price()));
        return prices;
    }

    record SharedClose(LocalDate date, BigDecimal left, BigDecimal right) {}

    record Period(String key, LocalDate startDate, BigDecimal leftReturn, BigDecimal rightReturn) {}
}
