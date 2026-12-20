package io.github.aguerredev.market_watchlist.quotes.eodhd;

import java.util.Currency;
import java.util.List;
import java.util.Optional;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("postgres & eodhd")
public class ImportListingCatalog {

    private static final List<ImportableListing> LISTINGS = List.of(
            new ImportableListing(
                    "VUAA.XETRA", "VUAA", "Xetra", Currency.getInstance("EUR"))
    );

    public List<ImportableListing> listings() {
        return LISTINGS;
    }

    public Optional<ImportableListing> find(String providerSymbol) {
        return LISTINGS.stream()
                .filter(listing -> listing.providerSymbol().equals(providerSymbol))
                .findFirst();
    }
}