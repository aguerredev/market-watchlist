package io.github.aguerredev.market_watchlist.watchlist;

import java.util.Collection;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class SampleWatchlist implements WatchlistStore {

    private final Set<WatchlistEntry> entries = ConcurrentHashMap.newKeySet();

    public SampleWatchlist(Collection<WatchlistEntry> initialEntries) {
        entries.addAll(initialEntries);
    }

    @Override
    public Set<WatchlistEntry> entries() {
        return Set.copyOf(entries);
    }

    @Override
    public void add(WatchlistEntry entry) {
        entries.add(entry);
    }

    @Override
    public void remove(WatchlistEntry entry) {
        entries.remove(entry);
    }
}