CREATE TABLE watchlist_entries (
                                   ticker TEXT NOT NULL CHECK (btrim(ticker) <> ''),
                                   exchange TEXT NOT NULL CHECK (btrim(exchange) <> ''),
                                   PRIMARY KEY (ticker, exchange)
);