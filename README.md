# Market Watchlist

Market Watchlist is a web app for tracking stocks and ETFs. It shows sample
price history, daily changes, and a moving average with an explanation of
what the indicator suggests about recent price action.

## Current status

The sample catalog contains two ETF quotes, `DEMO` (Xetra, EUR) and `DEMO2`
(NYSE Arca, USD). Add or remove them from the watchlist. Select a saved
quote to see its latest close, daily change, moving average, and chart.

The 3-session simple moving average uses the last three closing prices.
A close above a rising average gives a bullish reading. A close below a
falling average gives a bearish reading. Opposing directions give a mixed
reading. A flat average or a close that matches the average gives a neutral
reading. The comparisons use the displayed price precision.

Use the language links to switch between English and Spanish. The browser
remembers the language choice and keeps the selected quote open.

## Run locally

Requires JDK 21. From the repository root, run:

```bash
./mvnw spring-boot:run
```

Open [localhost:8080](http://localhost:8080/). The default `demo` profile
starts with both sample listings and stores changes in the HTTP session.
It runs without a database or market data API key. The chart loads
Chart.js from jsDelivr and requires an internet connection in the browser.

## Run with PostgreSQL

Start PostgreSQL 17 with Docker Compose and activate the `postgres` profile:

```bash
docker compose up -d --wait
./mvnw spring-boot:run -Dspring-boot.run.profiles=postgres
```

This profile uses a single watchlist shared by browsers connected to the
same database. It starts empty on a fresh database. Add a quote from the
sample catalog and restart the app to verify that the entry is still there.

Flyway creates two tables:

| Table | Contents |
| --- | --- |
| `watchlist_entries` | Saved listings, keyed by ticker and exchange |
| `daily_closing_prices` | Closing prices, keyed by ticker, exchange, and trading date |

The daily closing prices table is ready for historical data. The chart
currently reads its prices from the in-memory sample catalog.

| Setting | Local default | Environment variable |
| --- | --- | --- |
| JDBC URL | `jdbc:postgresql://127.0.0.1:5433/market_watchlist` | `MARKET_WATCHLIST_DB_URL` |
| User | `market_watchlist` | `MARKET_WATCHLIST_DB_USER` |
| Password | `market_watchlist_dev` | `MARKET_WATCHLIST_DB_PASSWORD` |

To inspect the saved watchlist:

```bash
docker compose exec -T postgres psql -U market_watchlist -d market_watchlist -c "SELECT ticker, exchange FROM watchlist_entries ORDER BY ticker, exchange;"
```

Run `docker compose down` to stop and remove the database container.
The `postgres_data` volume preserves the database for the next start.

## Tests

Run the default build and tests without PostgreSQL:

```bash
./mvnw verify
```

To run the watchlist repository integration test against PostgreSQL:

```bash
docker compose up -d --wait
./mvnw -Dwatchlist.postgres.test=true -Dtest=PostgresWatchlistStoreTest test
```

The integration test rolls back its changes after each run.

## Architecture

Market Watchlist is a single Spring Boot application. Spring MVC handles HTTP
requests, Thymeleaf renders HTML on the server, and Chart.js draws the price
chart in the browser.

```mermaid
flowchart LR
    Browser[Browser and Chart.js]

    subgraph App[Spring Boot application]
        Web[Spring MVC controller]
        Views[Thymeleaf template]
        Catalog[Sample quote catalog]
        Indicators[Indicator calculations]
        Session[Session watchlist]
        Repository[JDBC watchlist repository]
        Migrations[Flyway migrations]
    end

    DB[(PostgreSQL)]

    Browser -->|HTTP request| Web
    Web -->|Page data| Views
    Views -->|HTML and chart data| Browser
    Web -->|Read sample closing prices| Catalog
    Web -->|Pass prices for calculation| Indicators
    Web -->|Demo profile| Session
    Web -->|Postgres profile| Repository
    Repository -->|Read and write watchlist entries| DB
    Migrations -->|Apply schema changes| DB
```

Flyway applies versioned schema changes from `src/main/resources/db/migration/`.
The watchlist repository loads its queries from `src/main/resources/sql/watchlist/`
once at startup and binds query parameters at execution time.

Closing prices are stored independently of watchlist membership. Removing a
listing from the watchlist leaves its historical prices available.

## Roadmap

1. Load sample closing prices into PostgreSQL and read them in the `postgres` profile.
2. Connect a market data provider while keeping the sample demo available.