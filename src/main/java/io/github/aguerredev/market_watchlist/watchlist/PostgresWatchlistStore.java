package io.github.aguerredev.market_watchlist.watchlist;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@Profile("postgres")
public class PostgresWatchlistStore implements WatchlistStore {

    private static final String SQL_DIRECTORY = "sql/watchlist/";
    private static final String SELECT_ENTRIES_FILE = "select-entries.sql";
    private static final String INSERT_ENTRY_FILE = "insert-entry.sql";
    private static final String DELETE_ENTRY_FILE = "delete-entry.sql";

    private final JdbcTemplate jdbc;
    private final String selectEntriesSql;
    private final String insertEntrySql;
    private final String deleteEntrySql;

    public PostgresWatchlistStore(JdbcTemplate jdbc) throws IOException {
        this.jdbc = jdbc;
        this.selectEntriesSql = loadSql(SELECT_ENTRIES_FILE);
        this.insertEntrySql = loadSql(INSERT_ENTRY_FILE);
        this.deleteEntrySql = loadSql(DELETE_ENTRY_FILE);
    }

    @Override
    public Set<WatchlistEntry> entries() {
        return Set.copyOf(jdbc.query(selectEntriesSql, (row, rowNumber) ->
                new WatchlistEntry(row.getString("ticker"), row.getString("exchange"))));
    }

    @Override
    public void add(WatchlistEntry entry) {
        jdbc.update(insertEntrySql, entry.ticker(), entry.exchange());
    }

    @Override
    public void remove(WatchlistEntry entry) {
        jdbc.update(deleteEntrySql, entry.ticker(), entry.exchange());
    }

    private static String loadSql(String fileName) throws IOException {
        return new ClassPathResource(SQL_DIRECTORY + fileName)
                .getContentAsString(StandardCharsets.UTF_8);
    }
}