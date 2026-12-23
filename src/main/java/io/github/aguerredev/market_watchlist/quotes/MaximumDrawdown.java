package io.github.aguerredev.market_watchlist.quotes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public record MaximumDrawdown(BigDecimal change, LocalDate peakDate, LocalDate troughDate) {

    public static Optional<MaximumDrawdown> fromChronologicalHistory(List<ClosingPrice> history) {
        if (history.isEmpty()) {
            return Optional.empty();
        }

        var peak = history.getFirst();
        MaximumDrawdown worst = null;
        for (var close : history) {
            if (close.price().compareTo(peak.price()) >= 0) {
                peak = close;
                continue;
            }

            var change = DailyChange.calculate(peak.price(), close.price());
            if (worst == null || change.compareTo(worst.change()) < 0) {
                worst = new MaximumDrawdown(change, peak.date(), close.date());
            }
        }
        return Optional.ofNullable(worst);
    }
}
