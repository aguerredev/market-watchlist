package io.github.aguerredev.market_watchlist.quotes.eodhd;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Currency;
import java.util.List;
import java.util.Optional;

import io.github.aguerredev.market_watchlist.watchlist.WatchlistEntry;
import io.github.aguerredev.market_watchlist.watchlist.WatchlistStore;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Profile("postgres")
public class ImportListingCatalog {

    private static final String SELECT_FILE = "sql/quotes/select-import-listings.sql";
    private static final String INSERT_FILE = "sql/quotes/insert-import-listing.sql";

    private final JdbcTemplate jdbc;
    private final WatchlistStore watchlist;
    private final String selectSql;
    private final String insertSql;

    public ImportListingCatalog(JdbcTemplate jdbc, WatchlistStore watchlist) throws IOException {
        this.jdbc = jdbc;
        this.watchlist = watchlist;
        this.selectSql = new ClassPathResource(SELECT_FILE).getContentAsString(StandardCharsets.UTF_8);
        this.insertSql = new ClassPathResource(INSERT_FILE).getContentAsString(StandardCharsets.UTF_8);
    }

    public List<ImportableListing> listings() {
        return jdbc.query(selectSql, (row, rowNumber) -> new ImportableListing(
                row.getString("provider_symbol"), row.getString("ticker"),
                row.getString("exchange"), Currency.getInstance(row.getString("currency")),
                row.getString("name")));
    }

    public Optional<ImportableListing> find(String providerSymbol) {
        return listings().stream()
                .filter(listing -> listing.providerSymbol().equals(providerSymbol))
                .findFirst();
    }

    @Transactional
    public void registerAndFollow(ImportableListing listing) {
        jdbc.update(insertSql, listing.providerSymbol(), listing.ticker(), listing.exchange(),
                listing.currency().getCurrencyCode(), listing.name());

        var stored = find(listing.providerSymbol()).orElseThrow();
        watchlist.add(new WatchlistEntry(stored.ticker(), stored.exchange()));
    }
}
