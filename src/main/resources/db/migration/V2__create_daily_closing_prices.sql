CREATE TABLE daily_closing_prices (
                                      ticker TEXT NOT NULL CHECK (btrim(ticker) <> ''),
                                      exchange TEXT NOT NULL CHECK (btrim(exchange) <> ''),
                                      trading_date DATE NOT NULL,
                                      currency TEXT NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
    closing_price NUMERIC NOT NULL CHECK (
        closing_price > 0 AND closing_price < 'Infinity'::NUMERIC
    ),
    PRIMARY KEY (ticker, exchange, trading_date)
);