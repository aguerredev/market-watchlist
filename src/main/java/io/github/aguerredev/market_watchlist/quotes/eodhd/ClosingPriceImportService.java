package io.github.aguerredev.market_watchlist.quotes.eodhd;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import io.github.aguerredev.market_watchlist.quotes.ClosingPrice;
import io.github.aguerredev.market_watchlist.quotes.PostgresClosingPriceRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

@Service
@Profile("postgres & eodhd")
public class ClosingPriceImportService {

    private static final int HISTORICAL_DAYS = 365;
    private static final Duration RETRY_DELAY = Duration.ofMinutes(1);

    private final EodhdClosingPriceClient client;
    private final PostgresClosingPriceRepository repository;
    private final Clock clock;
    private final EodhdRequestBudget budget;
    private final Map<String, Instant> lastAttempts = new HashMap<>();
    private final Map<String, Instant> successfulImports = new HashMap<>();

    public ClosingPriceImportService(
            EodhdClosingPriceClient client,
            PostgresClosingPriceRepository repository,
            Clock clock, EodhdRequestBudget budget) {
        this.client = client;
        this.repository = repository;
        this.clock = clock;
        this.budget = budget;
    }

    public synchronized Result importPrices(ImportableListing listing) {
        var now = clock.instant();
        var today = LocalDate.ofInstant(now, ZoneOffset.UTC);
        var symbol = listing.providerSymbol();

        var lastSuccessfulImport = successfulImports.get(symbol);
        if (lastSuccessfulImport != null
                && today.equals(LocalDate.ofInstant(lastSuccessfulImport, ZoneOffset.UTC))) {
            return Result.ALREADY_IMPORTED;
        }

        var lastAttempt = lastAttempts.get(symbol);
        if (lastAttempt != null && now.isBefore(lastAttempt.plus(RETRY_DELAY))) {
            return Result.RETRY_LATER;
        }

        var endDate = today.minusDays(1);
        LocalDate startDate;
        try {
            startDate = refreshStartDate(listing, endDate);
        } catch (DataAccessException exception) {
            return Result.STORAGE_ERROR;
        }

        if (!budget.tryAcquire(today)) {
            return Result.DAILY_LIMIT_REACHED;
        }

        lastAttempts.put(symbol, now);

        List<ClosingPrice> prices;
        try {
            prices = client.fetch(symbol, startDate, endDate);
        } catch (IllegalStateException exception) {
            return Result.PROVIDER_ERROR;
        }

        if (prices.isEmpty()) {
            return Result.NO_PRICES;
        }

        try {
            repository.saveAll(listing.ticker(), listing.exchange(), listing.currency(), prices);
        } catch (DataAccessException exception) {
            return Result.STORAGE_ERROR;
        }

        successfulImports.put(symbol, clock.instant());
        return Result.IMPORTED;
    }

    private LocalDate refreshStartDate(ImportableListing listing, LocalDate endDate) {
        var earliestAllowedDate = endDate.minusDays(HISTORICAL_DAYS - 1);
        var latestStoredDate = repository.latestDate(
                listing.ticker(), listing.exchange(), listing.currency());

        return latestStoredDate
                .filter(date -> !date.isBefore(earliestAllowedDate))
                .map(date -> date.isAfter(endDate) ? endDate : date)
                .orElse(earliestAllowedDate);
    }

    public List<ClosingPrice> savedPrices(ImportableListing listing) {
        return repository.findAll(listing.ticker(), listing.exchange(), listing.currency());
    }

    public synchronized Optional<Instant> lastSuccessfulImport(ImportableListing listing) {
        return Optional.ofNullable(successfulImports.get(listing.providerSymbol()));
    }

    public enum Result {
        ALREADY_IMPORTED,
        DAILY_LIMIT_REACHED,
        IMPORTED,
        NO_PRICES,
        PROVIDER_ERROR,
        RETRY_LATER,
        STORAGE_ERROR
    }
}