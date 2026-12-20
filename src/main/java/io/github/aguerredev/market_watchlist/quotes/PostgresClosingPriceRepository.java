package io.github.aguerredev.market_watchlist.quotes;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Currency;
import java.util.List;

import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@Profile("postgres")
public class PostgresClosingPriceRepository {

    private static final String SELECT_CLOSING_PRICES_FILE =
            "sql/quotes/select-closing-prices.sql";

    private final JdbcTemplate jdbc;
    private final String selectClosingPricesSql;

    public PostgresClosingPriceRepository(JdbcTemplate jdbc) throws IOException {
        this.jdbc = jdbc;
        this.selectClosingPricesSql = new ClassPathResource(SELECT_CLOSING_PRICES_FILE)
                .getContentAsString(StandardCharsets.UTF_8);
    }

    public List<ClosingPrice> findAll(String ticker, String exchange, Currency currency) {
        return jdbc.query(
                selectClosingPricesSql,
                (row, rowNumber) -> new ClosingPrice(
                        row.getObject("trading_date", LocalDate.class),
                        row.getBigDecimal("closing_price")),
                ticker, exchange, currency.getCurrencyCode());
    }
}