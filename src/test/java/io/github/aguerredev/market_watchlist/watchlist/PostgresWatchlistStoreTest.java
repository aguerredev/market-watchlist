package io.github.aguerredev.market_watchlist.watchlist;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("postgres")
@Transactional
@EnabledIfSystemProperty(named = "watchlist.postgres.test", matches = "true")
class PostgresWatchlistStoreTest {

    @Autowired
    private WatchlistStore watchlist;

    @Test
    void savesUniqueListingsAndRemovesOnlyTheMatchingExchange() {
        var ticker = "TEST-" + UUID.randomUUID();
        var xetra = new WatchlistEntry(ticker, "Xetra");
        var nyse = new WatchlistEntry(ticker, "NYSE Arca");

        watchlist.add(xetra);
        watchlist.add(xetra);
        watchlist.add(nyse);

        var entries = watchlist.entries();
        assertTrue(entries.contains(xetra));
        assertTrue(entries.contains(nyse));

        watchlist.remove(xetra);

        var remaining = watchlist.entries();
        assertFalse(remaining.contains(xetra));
        assertTrue(remaining.contains(nyse));
    }
}