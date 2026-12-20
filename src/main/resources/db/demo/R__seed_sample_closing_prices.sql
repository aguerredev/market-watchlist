INSERT INTO daily_closing_prices (ticker, exchange, trading_date, currency, closing_price)
VALUES
    ('DEMO', 'Xetra', DATE '2026-12-07', 'EUR', 98.50),
    ('DEMO', 'Xetra', DATE '2026-12-08', 'EUR', 99.75),
    ('DEMO', 'Xetra', DATE '2026-12-09', 'EUR', 99.25),
    ('DEMO', 'Xetra', DATE '2026-12-10', 'EUR', 100.00),
    ('DEMO', 'Xetra', DATE '2026-12-11', 'EUR', 102.50),
    ('DEMO2', 'NYSE Arca', DATE '2026-12-07', 'USD', 51.00),
    ('DEMO2', 'NYSE Arca', DATE '2026-12-08', 'USD', 50.75),
    ('DEMO2', 'NYSE Arca', DATE '2026-12-09', 'USD', 50.50),
    ('DEMO2', 'NYSE Arca', DATE '2026-12-10', 'USD', 50.00),
    ('DEMO2', 'NYSE Arca', DATE '2026-12-11', 'USD', 49.00)
    ON CONFLICT (ticker, exchange, trading_date) DO NOTHING;