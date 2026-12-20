INSERT INTO daily_closing_prices (ticker, exchange, trading_date, currency, closing_price)
VALUES (?, ?, ?, ?, ?)
    ON CONFLICT (ticker, exchange, trading_date) DO UPDATE
                                                        SET currency = EXCLUDED.currency,
                                                        closing_price = EXCLUDED.closing_price;