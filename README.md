# Market Watchlist

Market Watchlist is a web app for tracking stocks and ETFs. Its goal is to
show price history, daily changes, and indicators such as moving averages,
with a short explanation of what each indicator measures.

## Current status

The home page starts with two sample ETF quotes, `DEMO` (Xetra, EUR) and
`DEMO2` (NYSE Arca, USD). Select a quote to view its latest close, daily
change, moving average, and chart of five closing prices.

You can remove quotes from the watchlist and add them again from the sample
catalog. Watchlist changes are stored in the HTTP session. When the list
is empty, the page prompts you to add a quote.

The 3-session simple moving average uses the last three closes. A close above
a rising average gives a bullish reading. A close below a falling average
gives a bearish reading. Opposing directions give a mixed reading. A flat
average or a close that matches the average gives a neutral reading. The
comparisons use the displayed price precision.

Use the language links in the header to switch between English and Spanish.
The browser remembers your language choice, and switching languages keeps
the selected quote open.

## Run locally

Requires JDK 21. From the repository root, run:

```bash
./mvnw spring-boot:run
```

Open [localhost:8080](http://localhost:8080/) to see the sample watchlist.
The default `demo` profile runs without a database or market data API key.
The chart loads Chart.js from jsDelivr and requires an internet connection
in the browser.

## Run with PostgreSQL

Start PostgreSQL 17 with Docker Compose and run the app with the `postgres`
profile:

```bash
docker compose up -d --wait
./mvnw spring-boot:run -Dspring-boot.run.profiles=postgres
```

Flyway applies `V1__create_watchlist_entries.sql` at startup. The table uses
ticker and exchange as its composite primary key. The UI currently reads
and writes watchlist entries in the HTTP session. Connecting those actions
to PostgreSQL is the next persistence step.

| Setting | Local default | Environment variable |
| --- | --- | --- |
| JDBC URL | `jdbc:postgresql://127.0.0.1:5433/market_watchlist` | `MARKET_WATCHLIST_DB_URL` |
| User | `market_watchlist` | `MARKET_WATCHLIST_DB_USER` |
| Password | `market_watchlist_dev` | `MARKET_WATCHLIST_DB_PASSWORD` |

To check that Flyway applied the migration, run this in another terminal:

```bash
docker compose exec -T postgres psql -U market_watchlist -d market_watchlist -c "SELECT version, description, success FROM flyway_schema_history WHERE version = '1';"
```

Run `docker compose down` to stop and remove the container. The
`postgres_data` volume preserves the database for the next start.

## Tests

Run the build and tests from the repository root:

```bash
./mvnw verify
```

Unit tests cover daily changes, moving average windows, trend readings,
and adding or removing entries from the watchlist. The default test run
uses the demo profile.

## Architecture

Market Watchlist is a single Spring Boot application. Spring MVC handles
web requests, Thymeleaf renders HTML on the server, and Chart.js draws
the price chart in the browser. The `postgres` profile connects the app
to PostgreSQL and applies schema migrations with Flyway.

The diagram shows the planned flow once the app reads and writes data
through the persistence layer.

```mermaid
flowchart LR
    Browser[Browser and Chart.js]

    subgraph App[Spring Boot application]
        Web[Spring MVC controllers]
        Views[Thymeleaf templates]
        Quotes[Quote service]
        Indicators[Indicator calculations]
        Provider[Market data client]
        Storage[Persistence]
        Migrations[Flyway migrations]
    end

    API[Market data provider]
    DB[(PostgreSQL)]

    Browser -->|HTTP request| Web
    Web -->|Page data| Views
    Views -->|Rendered HTML and chart data| Browser
    Web -->|Request quote data| Quotes
    Quotes -->|Pass prices for calculation| Indicators
    Quotes -->|Fetch market data| Provider
    Quotes -->|Read and save price history| Storage
    Web -->|Read and update the watchlist| Storage
    Provider --> API
    Storage --> DB
    Migrations -->|Apply schema changes| DB
```

### Responsibilities

- **Web** handles requests and prepares the data displayed on each page.
  Thymeleaf renders that data and uses translation files for interface text.
  Chart.js displays the price history in the browser.
- **Quote service** will coordinate fetching and storing prices for a listing.
- **Indicator calculations** take prices as input and calculate daily changes,
  moving averages, and short-term readings.
- **Market data client** will retrieve historical prices and convert the
  provider's response into the app's quote format.
- **Persistence** uses Flyway to manage the PostgreSQL schema. A repository
  will read and write watchlist entries in a later increment.

## Roadmap

1. Read and write watchlist entries in PostgreSQL.
2. Persist price history.
3. Connect a market data provider while keeping the sample demo available.