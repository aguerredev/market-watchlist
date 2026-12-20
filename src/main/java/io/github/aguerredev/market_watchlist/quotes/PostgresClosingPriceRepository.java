package io.github.aguerredev.market_watchlist.quotes;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Currency;
import java.util.List;
import java.util.Optional;

import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Profile("postgres")
public class PostgresClosingPriceRepository {

    private static final String SELECT_CLOSING_PRICES_FILE =
            "sql/quotes/select-closing-prices.sql";
    private static final String SELECT_LATEST_CLOSING_DATE_FILE =
            "sql/quotes/select-latest-closing-date.sql";
    private static final String UPSERT_CLOSING_PRICE_FILE =
            "sql/quotes/upsert-closing-price.sql";

    private final JdbcTemplate jdbc;
    private final String selectClosingPricesSql;
    private final String selectLatestClosingDateSql;
    private final String upsertClosingPriceSql;

    public PostgresClosingPriceRepository(JdbcTemplate jdbc) throws IOException {
        this.jdbc = jdbc;
        this.selectClosingPricesSql = loadSql(SELECT_CLOSING_PRICES_FILE);
        this.selectLatestClosingDateSql = loadSql(SELECT_LATEST_CLOSING_DATE_FILE);
        this.upsertClosingPriceSql = loadSql(UPSERT_CLOSING_PRICE_FILE);
    }

    public List<ClosingPrice> findAll(String ticker, String exchange, Currency currency) {
        return jdbc.query(
                selectClosingPricesSql,
                (row, rowNumber) -> new ClosingPrice(
                        row.getObject("trading_date", LocalDate.class),
                        row.getBigDecimal("closing_price")),
                ticker, exchange, currency.getCurrencyCode());
    }

    public Optional<LocalDate> latestDate(String ticker, String exchange, Currency currency) {
        return jdbc.query(
                selectLatestClosingDateSql,
                (row, rowNumber) -> row.getObject("trading_date", LocalDate.class),
                ticker, exchange, currency.getCurrencyCode())
                .stream()
                .findFirst();
    }

    @Transactional
    public void saveAll(
            String ticker, String exchange, Currency currency, List<ClosingPrice> history) {
        var parameters = history.stream()
                .map(close -> new Object[]{
                        ticker, exchange, close.date(), currency.getCurrencyCode(), close.price()
                })
                .toList();

        jdbc.batchUpdate(upsertClosingPriceSql, parameters);
    }

    private static String loadSql(String path) throws IOException {
        return new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
    }
}