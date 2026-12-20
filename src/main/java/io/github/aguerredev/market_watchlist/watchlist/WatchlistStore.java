package io.github.aguerredev.market_watchlist.watchlist;

import java.util.Set;

public interface WatchlistStore {

    Set<WatchlistEntry> entries();

    void add(WatchlistEntry entry);

    void remove(WatchlistEntry entry);
}
