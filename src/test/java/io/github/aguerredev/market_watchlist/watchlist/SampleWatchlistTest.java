package io.github.aguerredev.market_watchlist.watchlist;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SampleWatchlistTest {

    private static final WatchlistEntry XETRA_ENTRY = new WatchlistEntry("DEMO", "Xetra");
    private static final WatchlistEntry NYSE_ENTRY = new WatchlistEntry("DEMO", "NYSE Arca");

    @Test
    void addingTheSameEntryTwiceKeepsOneEntry() {
        var watchlist = new SampleWatchlist(List.of());

        watchlist.add(XETRA_ENTRY);
        watchlist.add(XETRA_ENTRY);

        assertEquals(Set.of(XETRA_ENTRY), watchlist.entries());
    }

    @Test
    void removingAnEntryKeepsTheSameTickerOnAnotherExchange() {
        var watchlist = new SampleWatchlist(List.of(XETRA_ENTRY, NYSE_ENTRY));

        watchlist.remove(XETRA_ENTRY);

        assertEquals(Set.of(NYSE_ENTRY), watchlist.entries());
    }

    @Test
    void canRemoveTheLastEntryAndAddItAgain() {
        var watchlist = new SampleWatchlist(List.of(XETRA_ENTRY));

        watchlist.remove(XETRA_ENTRY);
        assertTrue(watchlist.entries().isEmpty());

        watchlist.add(XETRA_ENTRY);
        assertEquals(Set.of(XETRA_ENTRY), watchlist.entries());
    }
}