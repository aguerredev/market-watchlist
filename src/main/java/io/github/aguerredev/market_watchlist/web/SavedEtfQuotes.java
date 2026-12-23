package io.github.aguerredev.market_watchlist.web;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet;
import io.github.aguerredev.market_watchlist.quotes.ExternalQuoteHistory;
import io.github.aguerredev.market_watchlist.quotes.PostgresClosingPriceRepository;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ImportListingCatalog;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ImportableListing;
import org.springframework.stereotype.Component;

@Component
class SavedEtfQuotes {

    private final Optional<ImportListingCatalog> catalog;
    private final Optional<PostgresClosingPriceRepository> prices;

    SavedEtfQuotes(Optional<ImportListingCatalog> catalog, Optional<PostgresClosingPriceRepository> prices) {
        this.catalog = catalog;
        this.prices = prices;
    }

    List<ImportableListing> matchingListings(EtfFactsheet factsheet) {
        if (factsheet.listings().isEmpty() || catalog.isEmpty() || prices.isEmpty()) {
            return List.of();
        }

        return catalog.orElseThrow().listings().stream()
                .filter(saved -> matches(factsheet, saved))
                .toList();
    }

    List<ImportableListing> listingsWithHistory(EtfFactsheet factsheet, ImportableListing current) {
        return matchingListings(factsheet).stream()
                .filter(listing -> listing.equals(current) || hasHistory(listing))
                .toList();
    }

    private boolean hasHistory(ImportableListing listing) {
        return prices.flatMap(repository -> repository.latestDate(
                listing.ticker(), listing.exchange(), listing.currency())).isPresent();
    }

    Optional<ExternalQuoteHistory> history(EtfFactsheet factsheet, ImportableListing listing) {
        return prices.map(repository -> repository.findAll(listing.ticker(), listing.exchange(), listing.currency()))
                .filter(closes -> !closes.isEmpty())
                .map(closes -> new ExternalQuoteHistory(
                        factsheet.source(), factsheet.name(), listing.currency(), closes, false));
    }

    static boolean matches(EtfFactsheet factsheet, ImportableListing saved) {
        return factsheet.listings().stream().anyMatch(published -> matches(published, saved));
    }

    private static boolean matches(EtfFactsheet.Listing published, ImportableListing saved) {
        var market = switch (published.exchange().toLowerCase(Locale.ROOT)) {
            case "deutsche boerse xetra" -> "Xetra";
            case "euronext amsterdam" -> "AS";
            default -> published.exchange();
        };
        return published.ticker().equalsIgnoreCase(saved.ticker()) && market.equalsIgnoreCase(saved.exchange())
                && published.currency().equals(saved.currency().getCurrencyCode());
    }
}
