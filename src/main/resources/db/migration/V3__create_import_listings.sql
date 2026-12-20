CREATE TABLE import_listings (
    provider_symbol TEXT PRIMARY KEY CHECK (btrim(provider_symbol) <> ''),
    ticker TEXT NOT NULL CHECK (btrim(ticker) <> ''),
    exchange TEXT NOT NULL CHECK (btrim(exchange) <> ''),
    currency TEXT NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
    name TEXT NOT NULL CHECK (btrim(name) <> ''),
    UNIQUE (ticker, exchange)
);

-- Preserve the identity of VUAA rows already stored by the original importer.
INSERT INTO import_listings (provider_symbol, ticker, exchange, currency, name)
VALUES ('VUAA.XETRA', 'VUAA', 'Xetra', 'EUR', 'Vanguard S&P 500 UCITS ETF');
