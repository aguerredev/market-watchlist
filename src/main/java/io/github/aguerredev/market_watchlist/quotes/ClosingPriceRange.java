package io.github.aguerredev.market_watchlist.quotes;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public record ClosingPriceRange(
        BigDecimal low,
        BigDecimal high,
        LocalDate firstCloseDate,
        LocalDate lastCloseDate,
        boolean partialHistory,
        Optional<BigDecimal> position) {

    private static final int WINDOW_WEEKS = 52;

    public static ClosingPriceRange fromChronologicalHistory(List<ClosingPrice> history) {
        if (history.isEmpty()) {
            throw new IllegalArgumentException("At least one closing price is required");
        }

        var latest = history.getLast();
        var cutoff = latest.date().minusWeeks(WINDOW_WEEKS);
        var firstDate = latest.date();
        var low = latest.price();
        var high = latest.price();

        for (var close : history.reversed()) {
            if (close.date().isBefore(cutoff)) {
                break;
            }

            firstDate = close.date();
            low = low.min(close.price());
            high = high.max(close.price());
        }

        var width = high.subtract(low);
        var position = width.signum() == 0
                ? Optional.<BigDecimal>empty()
                : Optional.of(latest.price().subtract(low).divide(width, MathContext.DECIMAL128));

        return new ClosingPriceRange(
                low, high, firstDate, latest.date(), history.getFirst().date().isAfter(cutoff), position);
    }
}
