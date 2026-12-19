package io.github.aguerredev.market_watchlist.quotes;

import java.math.BigDecimal;

public enum MovingAverageTrend {

    BULLISH,
    BEARISH,
    MIXED,
    NEUTRAL;

    public static MovingAverageTrend assess(
            BigDecimal latestClose, BigDecimal currentAverage, BigDecimal previousAverage) {
        var pricePosition = latestClose.compareTo(currentAverage);
        var averageDirection = currentAverage.compareTo(previousAverage);

        if (pricePosition == 0 || averageDirection == 0) {
            return NEUTRAL;
        }

        if (pricePosition > 0 && averageDirection > 0) {
            return BULLISH;
        }

        if (pricePosition < 0 && averageDirection < 0) {
            return BEARISH;
        }

        return MIXED;
    }
}