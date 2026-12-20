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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessException;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
@Profile("postgres & eodhd")
public class ClosingPriceImportService {

    private static final int HISTORICAL_DAYS = 365;
    private static final int DAILY_ATTEMPT_LIMIT = 20;
    private static final Duration RETRY_DELAY = Duration.ofMinutes(1);
    private static final Duration CONNECTION_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(15);

    private final EodhdClosingPriceClient client;
    private final PostgresClosingPriceRepository repository;
    private final Clock clock;
    private final Map<String, Instant> lastAttempts = new HashMap<>();
    private final Map<String, Instant> successfulImports = new HashMap<>();

    private LocalDate attemptDay;
    private int dailyAttempts;

    @Autowired
    public ClosingPriceImportService(
            PostgresClosingPriceRepository repository,
            @Value("${EODHD_API_TOKEN}") String apiToken) {
        this(createClient(apiToken), repository, Clock.systemUTC());
    }

    ClosingPriceImportService(
            EodhdClosingPriceClient client,
            PostgresClosingPriceRepository repository,
            Clock clock) {
        this.client = client;
        this.repository = repository;
        this.clock = clock;
    }

    public synchronized Result importPrices(ImportableListing listing) {
        var now = clock.instant();
        var today = LocalDate.ofInstant(now, ZoneOffset.UTC);
        var symbol = listing.providerSymbol();

        if (!today.equals(attemptDay)) {
            attemptDay = today;
            dailyAttempts = 0;
        }

        var lastSuccessfulImport = successfulImports.get(symbol);
        if (lastSuccessfulImport != null
                && today.equals(LocalDate.ofInstant(lastSuccessfulImport, ZoneOffset.UTC))) {
            return Result.ALREADY_IMPORTED;
        }

        var lastAttempt = lastAttempts.get(symbol);
        if (lastAttempt != null && now.isBefore(lastAttempt.plus(RETRY_DELAY))) {
            return Result.RETRY_LATER;
        }

        if (dailyAttempts >= DAILY_ATTEMPT_LIMIT) {
            return Result.DAILY_LIMIT_REACHED;
        }

        lastAttempts.put(symbol, now);
        dailyAttempts++;

        var endDate = today.minusDays(1);
        var startDate = endDate.minusDays(HISTORICAL_DAYS - 1);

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

    public List<ClosingPrice> savedPrices(ImportableListing listing) {
        return repository.findAll(listing.ticker(), listing.exchange(), listing.currency());
    }

    public synchronized Optional<Instant> lastSuccessfulImport(ImportableListing listing) {
        return Optional.ofNullable(successfulImports.get(listing.providerSymbol()));
    }

    private static EodhdClosingPriceClient createClient(String apiToken) {
        if (apiToken.isBlank()) {
            throw new IllegalArgumentException("EODHD_API_TOKEN must contain an API token");
        }

        var requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(CONNECTION_TIMEOUT);
        requestFactory.setReadTimeout(READ_TIMEOUT);

        return new EodhdClosingPriceClient(
                RestClient.builder().requestFactory(requestFactory), apiToken);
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