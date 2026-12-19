package io.github.aguerredev.market_watchlist.quotes;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.List;

public final class MovingAverage {

    private MovingAverage() {
    }

    public static BigDecimal calculate(List<BigDecimal> closingPrices, int period) {
        if (period < 1 || period > closingPrices.size()) {
            throw new IllegalArgumentException(
                    "Period must be between 1 and the number of closing prices");
        }

        var recentPrices = closingPrices.subList(
                closingPrices.size() - period, closingPrices.size());
        var total = recentPrices.stream().reduce(BigDecimal.ZERO, BigDecimal::add);

        return total.divide(BigDecimal.valueOf(period), MathContext.DECIMAL128);
    }
}
