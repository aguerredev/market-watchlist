package io.github.aguerredev.market_watchlist.web;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

record EtfAllocationView(int leftPercent, int maxPercent, String leftShare, String rightShare,
        String ongoingCharge, List<HoldingWeight> holdings) {

    static final int MAX_PERCENT = 100;
    static final int DEFAULT_LEFT_PERCENT = MAX_PERCENT / 2;
    private static final int PERCENT_SCALE = 2;

    static EtfAllocationView of(int leftPercent, Optional<BigDecimal> leftCharge, Optional<BigDecimal> rightCharge,
            HoldingsComparison.View holdings, Locale locale) {
        var left = share(leftPercent);
        var right = BigDecimal.ONE.subtract(left);
        var format = NumberFormat.getPercentInstance(locale);
        format.setMaximumFractionDigits(4);
        var charge = leftCharge.flatMap(leftRate -> rightCharge.map(rightRate ->
                format.format(weighted(leftRate, rightRate, left)))).orElse(null);
        format.setMaximumFractionDigits(PERCENT_SCALE);
        var positions = holdings.rows().stream()
                .map(row -> new HoldingWeight(row.name(),
                        format.format(weighted(row.leftWeight(), row.rightWeight(), left))))
                .toList();
        return new EtfAllocationView(leftPercent, MAX_PERCENT, format.format(left), format.format(right),
                charge, positions);
    }

    static BigDecimal share(int percent) {
        return BigDecimal.valueOf(percent, PERCENT_SCALE);
    }

    static BigDecimal weighted(BigDecimal left, BigDecimal right, BigDecimal leftShare) {
        return left.multiply(leftShare).add(right.multiply(BigDecimal.ONE.subtract(leftShare)));
    }

    public record HoldingWeight(String name, String weight) {}
}
