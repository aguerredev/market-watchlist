package io.github.aguerredev.market_watchlist.watchlist;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SampleWatchlistTest {

    private static final String DEMO = "DEMO";
    private static final String DEMO2 = "DEMO2";

    @Test
    void addingTheSameSymbolTwiceKeepsOneEntry() {
        var watchlist = new SampleWatchlist(List.of());

        watchlist.add(DEMO);
        watchlist.add(DEMO);

        assertEquals(Set.of(DEMO), watchlist.symbols());
    }

    @Test
    void removingASymbolKeepsTheOtherEntries() {
        var watchlist = new SampleWatchlist(List.of(DEMO, DEMO2));

        watchlist.remove(DEMO);

        assertEquals(Set.of(DEMO2), watchlist.symbols());
    }

    @Test
    void canRemoveTheLastSymbolAndAddItAgain() {
        var watchlist = new SampleWatchlist(List.of(DEMO));

        watchlist.remove(DEMO);
        assertTrue(watchlist.symbols().isEmpty());

        watchlist.add(DEMO);
        assertEquals(Set.of(DEMO), watchlist.symbols());
    }
}