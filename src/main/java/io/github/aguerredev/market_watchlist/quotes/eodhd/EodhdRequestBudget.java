package io.github.aguerredev.market_watchlist.quotes.eodhd;

import java.time.LocalDate;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("postgres & eodhd")
public class EodhdRequestBudget {

    private static final int DAILY_LIMIT = 20;

    private LocalDate currentDay;
    private int attempts;

    public synchronized boolean tryAcquire(LocalDate utcDay) {
        if (!utcDay.equals(currentDay)) {
            currentDay = utcDay;
            attempts = 0;
        }

        if (attempts >= DAILY_LIMIT) {
            return false;
        }

        attempts++;
        return true;
    }
}
