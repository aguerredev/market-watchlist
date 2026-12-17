package io.github.aguerredev.market_watchlist.quotes;

import java.math.BigDecimal;
import java.math.MathContext;

public final class DailyChange {

    private DailyChange() {
    }

    public static BigDecimal calculate(BigDecimal previousClose, BigDecimal latestClose) {
        if (previousClose.signum() <= 0) {
            throw new IllegalArgumentException("Previous close must be positive");
        }

        return latestClose.subtract(previousClose)
                .divide(previousClose, MathContext.DECIMAL128);
    }
}