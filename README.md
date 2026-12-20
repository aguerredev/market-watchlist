# Market Watchlist

Market Watchlist is a web app for tracking stocks and ETFs. It shows sample
price history, daily changes, and a moving average with an explanation of
what the indicator suggests about recent price action.

## Current status

The sample catalog contains two ETF quotes, `DEMO` (Xetra, EUR) and `DEMO2`
(NYSE Arca, USD). Add or remove them from the watchlist. Select a saved
quote to see its latest close, daily change, moving average, and chart.
The chart and indicators use the same closing price series.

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
starts with both sample listings, serves sample closing prices from memory,
and stores watchlist changes in the HTTP session. It runs without a database
or market data API key. The chart loads Chart.js from jsDelivr and requires
an internet connection in the browser.

## Run with PostgreSQL

Start PostgreSQL 17 with Docker Compose and activate the `postgres` profile:

```bash
docker compose up -d --wait
./mvnw spring-boot:run -Dspring-boot.run.profiles=postgres
```

Flyway creates the tables and loads five sample closing prices for each
listing. The app reads prices and watchlist entries from PostgreSQL.
The watchlist is shared by browsers connected to the same database and
starts empty on a fresh database. Add a listing from the sample catalog
to see its history.

| Setting | Local default | Environment variable |
| --- | --- | --- |
| JDBC URL | `jdbc:postgresql://127.0.0.1:5433/market_watchlist` | `MARKET_WATCHLIST_DB_URL` |
| User | `market_watchlist` | `MARKET_WATCHLIST_DB_USER` |
| Password | `market_watchlist_dev` | `MARKET_WATCHLIST_DB_PASSWORD` |

To inspect the stored price history:

```bash
docker compose exec -T postgres psql -U market_watchlist -d market_watchlist -c "SELECT ticker, exchange, trading_date, currency, closing_price FROM daily_closing_prices ORDER BY ticker, exchange, trading_date;"
```

Run `docker compose down` to stop and remove the database container.
The `postgres_data` volume preserves the database for the next start.

## Tests

Run the default build and tests without PostgreSQL:

```bash
./mvnw verify
```

To run the repository integration tests against the local PostgreSQL instance:

```bash
docker compose up -d --wait
./mvnw -Dwatchlist.postgres.test=true '-Dtest=PostgresWatchlistStoreTest,PostgresClosingPriceRepositoryTest' test
```

The integration tests cover watchlist changes and price queries. They
roll back their test data after each run.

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
        WatchlistRepository[JDBC watchlist repository]
        PriceRepository[JDBC closing price repository]
        Migrations[Flyway migrations and sample data]
    end

    DB[(PostgreSQL)]

    Browser -->|HTTP request| Web
    Web -->|Page data| Views
    Views -->|HTML and chart data| Browser
    Web -->|Listing details and demo prices| Catalog
    Web -->|Pass prices for calculation| Indicators
    Web -->|Demo profile| Session
    Web -->|Postgres profile| WatchlistRepository
    Web -->|Postgres profile| PriceRepository
    WatchlistRepository -->|Read and write watchlist entries| DB
    PriceRepository -->|Read closing prices| DB
    Migrations -->|Apply schema changes and load sample prices| DB
```

Schema migrations live in `src/main/resources/db/migration/`. The `postgres`
profile also loads sample data from `src/main/resources/db/demo/`.
Repositories load their queries from `src/main/resources/sql/` at startup.

Closing prices are stored independently of watchlist membership. Removing a
listing from the watchlist leaves its historical prices available.

## Roadmap

1. Connect a market data provider while keeping the sample demo available.