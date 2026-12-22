package io.github.aguerredev.market_watchlist.quotes.eodhd;

import io.github.aguerredev.market_watchlist.watchlist.WatchlistEntry;
import io.github.aguerredev.market_watchlist.watchlist.WatchlistStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@Profile("postgres & eodhd")
@ConditionalOnProperty(prefix = "market-watchlist.refresh", name = "enabled", havingValue = "true")
class ScheduledClosingPriceRefresh {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(ScheduledClosingPriceRefresh.class);
    private static final String UTC = "UTC";

    private final WatchlistStore watchlist;
    private final ImportListingCatalog catalog;
    private final ClosingPriceImportService importer;

    ScheduledClosingPriceRefresh(
            WatchlistStore watchlist, ImportListingCatalog catalog, ClosingPriceImportService importer) {
        this.watchlist = watchlist;
        this.catalog = catalog;
        this.importer = importer;
    }

    @Scheduled(cron = "${market-watchlist.refresh.cron}", zone = UTC)
    void refreshWatchedListings() {
        var entries = watchlist.entries();
        if (entries.isEmpty()) {
            return;
        }

        for (var listing : catalog.listings()) {
            if (!entries.contains(new WatchlistEntry(listing.ticker(), listing.exchange()))) {
                continue;
            }

            var result = importer.importPrices(listing);
            LOGGER.info("Scheduled closing price refresh for {}: {}", listing.providerSymbol(), result);

            if (result == ClosingPriceImportService.Result.DAILY_LIMIT_REACHED) {
                break;
            }
        }
    }
}
