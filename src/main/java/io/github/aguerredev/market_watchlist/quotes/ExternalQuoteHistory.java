package io.github.aguerredev.market_watchlist.quotes;

import java.net.URI;
import java.util.Currency;
import java.util.List;

public record ExternalQuoteHistory(
        URI source, String name, Currency currency, List<ClosingPrice> closes, boolean extendedHistory) {
    public ExternalQuoteHistory {
        closes = List.copyOf(closes);
    }
}
