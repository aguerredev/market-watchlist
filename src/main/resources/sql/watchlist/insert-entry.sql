INSERT INTO watchlist_entries (ticker, exchange)
VALUES (?, ?)
    ON CONFLICT (ticker, exchange) DO NOTHING;