package io.github.aguerredev.market_watchlist.quotes.eodhd;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.List;
import java.util.Optional;

import io.github.aguerredev.market_watchlist.quotes.ClosingPrice;
import io.github.aguerredev.market_watchlist.quotes.PostgresClosingPriceRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ClosingPriceImportServiceTest {

    private static final Currency EUR = Currency.getInstance("EUR");
    private static final String XETRA = "Xetra";
    private static final ImportableListing VUAA =
            new ImportableListing("VUAA.XETRA", "VUAA", XETRA, EUR, "Vanguard S&P 500 UCITS ETF");
    private static final ImportableListing SXR8 =
            new ImportableListing("SXR8.XETRA", "SXR8", XETRA, EUR, "iShares Core S&P 500 UCITS ETF");

    private static final LocalDate FROM = LocalDate.of(2025, 12, 12);
    private static final LocalDate TO = LocalDate.of(2026, 12, 11);
    private static final Instant NOW = Instant.parse("2026-12-12T12:00:00Z");
    private static final List<ClosingPrice> PRICES =
            List.of(new ClosingPrice(TO, new BigDecimal("102.50")));

    private final EodhdClosingPriceClient client = mock(EodhdClosingPriceClient.class);
    private final PostgresClosingPriceRepository repository =
            mock(PostgresClosingPriceRepository.class);
    private final EodhdRequestBudget budget = new EodhdRequestBudget();
    private final ClosingPriceImportService service =
            new ClosingPriceImportService(client, repository, Clock.fixed(NOW, ZoneOffset.UTC), budget);

    @Test
    void savesPricesAndSkipsAnotherCallForTheSameListingAndDay() {
        when(client.fetch(VUAA.providerSymbol(), FROM, TO)).thenReturn(PRICES);

        assertEquals(ClosingPriceImportService.Result.IMPORTED, service.importPrices(VUAA));
        assertEquals(ClosingPriceImportService.Result.ALREADY_IMPORTED, service.importPrices(VUAA));

        verify(client).fetch(VUAA.providerSymbol(), FROM, TO);
        verify(repository).saveAll(VUAA.ticker(), VUAA.exchange(), VUAA.currency(), PRICES);
        verify(repository).latestDate(VUAA.ticker(), VUAA.exchange(), VUAA.currency());
        verifyNoMoreInteractions(client, repository);
    }

    @Test
    void importingOneListingStillAllowsAnotherListingToBeImported() {
        when(client.fetch(VUAA.providerSymbol(), FROM, TO)).thenReturn(PRICES);
        when(client.fetch(SXR8.providerSymbol(), FROM, TO)).thenReturn(PRICES);

        assertEquals(ClosingPriceImportService.Result.IMPORTED, service.importPrices(VUAA));
        assertEquals(ClosingPriceImportService.Result.IMPORTED, service.importPrices(SXR8));

        verify(repository).saveAll(VUAA.ticker(), VUAA.exchange(), VUAA.currency(), PRICES);
        verify(repository).saveAll(SXR8.ticker(), SXR8.exchange(), SXR8.currency(), PRICES);
    }

    @Test
    void leavesStoredPricesAloneAndThrottlesRetriesWhenTheProviderFails() {
        when(client.fetch(VUAA.providerSymbol(), FROM, TO))
                .thenThrow(new IllegalStateException("EODHD returned HTTP 402"));

        assertEquals(ClosingPriceImportService.Result.PROVIDER_ERROR, service.importPrices(VUAA));
        assertEquals(ClosingPriceImportService.Result.RETRY_LATER, service.importPrices(VUAA));

        verify(client).fetch(VUAA.providerSymbol(), FROM, TO);
        verifyNoMoreInteractions(client);
        verify(repository, never()).saveAll(VUAA.ticker(), VUAA.exchange(), VUAA.currency(), PRICES);
    }

    @Test
    void sharesTheBudgetWithSearchRequests() {
        for (int attempt = 0; attempt < 20; attempt++) {
            org.junit.jupiter.api.Assertions.assertTrue(
                    budget.tryAcquire(LocalDate.ofInstant(NOW, ZoneOffset.UTC)));
        }

        assertEquals(ClosingPriceImportService.Result.DAILY_LIMIT_REACHED,
                service.importPrices(VUAA));
        verifyNoInteractions(client);
    }

    @Test
    void sharesTheDailyAttemptLimitAcrossListings() {
        int dailyLimit = 20;
        when(client.fetch(anyString(), eq(FROM), eq(TO))).thenReturn(List.of());

        for (int index = 0; index < dailyLimit; index++) {
            var ticker = "TEST" + index;
            var listing = new ImportableListing(ticker + ".XETRA", ticker, XETRA, EUR, ticker);

            assertEquals(ClosingPriceImportService.Result.NO_PRICES, service.importPrices(listing));
        }

        assertEquals(ClosingPriceImportService.Result.DAILY_LIMIT_REACHED,
                service.importPrices(VUAA));

        verify(client, times(dailyLimit)).fetch(anyString(), eq(FROM), eq(TO));
    }

    @Test
    void refreshIncludesTheLastStoredClose() {
        var lastSaved = TO.minusDays(3);
        when(repository.latestDate(VUAA.ticker(), VUAA.exchange(), VUAA.currency()))
                .thenReturn(Optional.of(lastSaved));
        var refreshed = List.of(
                new ClosingPrice(lastSaved, new BigDecimal("101.25")),
                new ClosingPrice(TO, new BigDecimal("102.50")));
        when(client.fetch(VUAA.providerSymbol(), lastSaved, TO)).thenReturn(refreshed);

        assertEquals(ClosingPriceImportService.Result.IMPORTED, service.importPrices(VUAA));

        verify(client).fetch(VUAA.providerSymbol(), lastSaved, TO);
        verify(repository).saveAll(VUAA.ticker(), VUAA.exchange(), VUAA.currency(), refreshed);
    }

    @Test
    void refreshClampsOldHistoryToTheProviderWindow() {
        when(repository.latestDate(VUAA.ticker(), VUAA.exchange(), VUAA.currency()))
                .thenReturn(Optional.of(FROM.minusDays(1)));
        when(client.fetch(VUAA.providerSymbol(), FROM, TO)).thenReturn(PRICES);

        assertEquals(ClosingPriceImportService.Result.IMPORTED, service.importPrices(VUAA));

        verify(client).fetch(VUAA.providerSymbol(), FROM, TO);
    }

    @Test
    void aDatabaseReadFailureDoesNotConsumeQuotaOrStartTheCooldown() {
        when(repository.latestDate(VUAA.ticker(), VUAA.exchange(), VUAA.currency()))
                .thenThrow(new DataAccessResourceFailureException("Database unavailable"))
                .thenReturn(Optional.empty());
        when(client.fetch(VUAA.providerSymbol(), FROM, TO)).thenReturn(PRICES);

        assertEquals(ClosingPriceImportService.Result.STORAGE_ERROR, service.importPrices(VUAA));
        verifyNoInteractions(client);
        assertEquals(ClosingPriceImportService.Result.IMPORTED, service.importPrices(VUAA));
    }
}