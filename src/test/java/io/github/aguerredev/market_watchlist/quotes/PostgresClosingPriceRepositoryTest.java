package io.github.aguerredev.market_watchlist.quotes;

import java.time.LocalDate;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@ActiveProfiles("postgres")
@Transactional
@EnabledIfSystemProperty(named = "watchlist.postgres.test", matches = "true")
class PostgresClosingPriceRepositoryTest {

    private static final String XETRA = "Xetra";
    private static final String NYSE_ARCA = "NYSE Arca";
    private static final Currency EUR = Currency.getInstance("EUR");
    private static final Currency USD = Currency.getInstance("USD");

    private static final LocalDate EARLIER_DATE = LocalDate.of(2026, 12, 9);
    private static final LocalDate LATER_DATE = LocalDate.of(2026, 12, 10);
    private static final LocalDate DIFFERENT_CURRENCY_DATE = LocalDate.of(2026, 12, 11);

    private static final String INSERT_TEST_PRICE = """
            INSERT INTO daily_closing_prices
                (ticker, exchange, trading_date, currency, closing_price)
            VALUES (?, ?, ?, ?, 100.00)
            """;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PostgresClosingPriceRepository repository;

    @Test
    void returnsOnlyMatchingClosingPricesInChronologicalOrder() {
        var ticker = "TEST-" + UUID.randomUUID();

        jdbc.update(INSERT_TEST_PRICE, ticker, XETRA, LATER_DATE, EUR.getCurrencyCode());
        jdbc.update(INSERT_TEST_PRICE, ticker, XETRA, EARLIER_DATE, EUR.getCurrencyCode());
        jdbc.update(INSERT_TEST_PRICE, ticker, NYSE_ARCA, EARLIER_DATE, EUR.getCurrencyCode());
        jdbc.update(INSERT_TEST_PRICE, ticker, XETRA, DIFFERENT_CURRENCY_DATE, USD.getCurrencyCode());

        var dates = repository.findAll(ticker, XETRA, EUR).stream()
                .map(ClosingPrice::date)
                .toList();

        assertEquals(List.of(EARLIER_DATE, LATER_DATE), dates);
        assertEquals(Optional.of(LATER_DATE), repository.latestDate(ticker, XETRA, EUR));
        assertEquals(Optional.empty(), repository.latestDate(ticker, NYSE_ARCA, USD));
    }
}