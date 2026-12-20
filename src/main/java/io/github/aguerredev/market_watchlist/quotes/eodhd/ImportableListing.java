package io.github.aguerredev.market_watchlist.quotes.eodhd;

import java.util.Currency;

public record ImportableListing(
        String providerSymbol,
        String ticker,
        String exchange,
        Currency currency) {
}