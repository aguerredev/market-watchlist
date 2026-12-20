package io.github.aguerredev.market_watchlist.quotes;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ClosingPrice(LocalDate date, BigDecimal price) {
}