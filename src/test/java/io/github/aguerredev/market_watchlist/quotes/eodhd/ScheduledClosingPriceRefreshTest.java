package io.github.aguerredev.market_watchlist.quotes.eodhd;

import java.util.Currency;
import java.util.List;
import java.util.Set;

import io.github.aguerredev.market_watchlist.watchlist.WatchlistEntry;
import io.github.aguerredev.market_watchlist.watchlist.WatchlistStore;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ScheduledClosingPriceRefreshTest {

    private static final String XETRA = "Xetra";
    private static final Currency EUR = Currency.getInstance("EUR");
    private static final ImportableListing VUAA =
            new ImportableListing("VUAA.XETRA", "VUAA", XETRA, EUR, "Vanguard S&P 500");
    private static final ImportableListing EUNL =
            new ImportableListing("EUNL.XETRA", "EUNL", XETRA, EUR, "iShares MSCI World");

    private final WatchlistStore watchlist = mock(WatchlistStore.class);
    private final ImportListingCatalog catalog = mock(ImportListingCatalog.class);
    private final ClosingPriceImportService importer = mock(ClosingPriceImportService.class);
    private final ScheduledClosingPriceRefresh job =
            new ScheduledClosingPriceRefresh(watchlist, catalog, importer);
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(ScheduledClosingPriceRefresh.class)
            .withBean(WatchlistStore.class, () -> watchlist)
            .withBean(ImportListingCatalog.class, () -> catalog)
            .withBean(ClosingPriceImportService.class, () -> importer)
            .withPropertyValues("market-watchlist.refresh.cron=-");

    @Test
    void skipsSampleEntriesAndUnfollowedListings() {
        when(watchlist.entries()).thenReturn(Set.of(
                new WatchlistEntry("DEMO", XETRA),
                new WatchlistEntry(EUNL.ticker(), EUNL.exchange())));
        when(catalog.listings()).thenReturn(List.of(VUAA, EUNL));
        when(importer.importPrices(EUNL)).thenReturn(ClosingPriceImportService.Result.IMPORTED);

        job.refreshWatchedListings();

        verify(importer).importPrices(EUNL);
        verifyNoMoreInteractions(importer);
    }

    @Test
    void stopsWhenTheSharedBudgetIsExhausted() {
        when(watchlist.entries()).thenReturn(Set.of(
                new WatchlistEntry(VUAA.ticker(), VUAA.exchange()),
                new WatchlistEntry(EUNL.ticker(), EUNL.exchange())));
        when(catalog.listings()).thenReturn(List.of(VUAA, EUNL));
        when(importer.importPrices(VUAA))
                .thenReturn(ClosingPriceImportService.Result.DAILY_LIMIT_REACHED);

        job.refreshWatchedListings();

        verify(importer).importPrices(VUAA);
        verifyNoMoreInteractions(importer);
    }

    @Test
    void makesNoImportCallsForAnEmptyWatchlist() {
        when(watchlist.entries()).thenReturn(Set.of());

        job.refreshWatchedListings();

        verifyNoInteractions(catalog, importer);
    }

    @Test
    void requiresAnExplicitOptInAndBothProfiles() {
        contextRunner.withPropertyValues("spring.profiles.active=postgres,eodhd")
                .run(context -> assertThat(context).doesNotHaveBean(ScheduledClosingPriceRefresh.class));

        contextRunner.withPropertyValues(
                        "spring.profiles.active=postgres", "market-watchlist.refresh.enabled=true")
                .run(context -> assertThat(context).doesNotHaveBean(ScheduledClosingPriceRefresh.class));

        contextRunner.withPropertyValues(
                        "spring.profiles.active=postgres,eodhd", "market-watchlist.refresh.enabled=true")
                .run(context -> assertThat(context).hasSingleBean(ScheduledClosingPriceRefresh.class));
    }
}
