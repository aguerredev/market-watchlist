INSERT INTO import_listings (provider_symbol, ticker, exchange, currency, name)
VALUES (?, ?, ?, ?, ?)
ON CONFLICT (provider_symbol) DO NOTHING;
