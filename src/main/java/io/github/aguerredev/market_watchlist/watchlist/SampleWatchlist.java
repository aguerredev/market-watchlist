package io.github.aguerredev.market_watchlist.watchlist;

import java.util.Collection;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class SampleWatchlist {

    private final Set<String> symbols = ConcurrentHashMap.newKeySet();

    public SampleWatchlist(Collection<String> initialSymbols) {
        symbols.addAll(initialSymbols);
    }

    public void add(String symbol) {
        symbols.add(symbol);
    }

    public void remove(String symbol) {
        symbols.remove(symbol);
    }

    public Set<String> symbols() {
        return Set.copyOf(symbols);
    }
}