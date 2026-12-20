# Market Watchlist

Market Watchlist is a web app for tracking stocks and ETFs. It shows
price history, daily changes, and moving averages with explanations of
what they suggest about recent price action.

## Current status

The watchlist includes two sample ETF quotes, `DEMO` (Xetra, EUR) and `DEMO2`
(NYSE Arca, USD). Add or remove them from the watchlist. Select a saved
quote to see its latest close, daily change, moving average, and chart.

The 3-session simple moving average uses the last three closing prices.
A close above a rising average gives a bullish reading. A close below
a falling average gives a bearish reading. Opposing directions give a
mixed reading. A flat average or a close that matches the average gives
a neutral reading at the displayed price precision.

Use the language links on the home page to switch between English and
Spanish. The browser remembers the selected language.

## Run locally

Requires JDK 21. From the repository root, run:

```bash
./mvnw spring-boot:run
```

Open [localhost:8080](http://localhost:8080/). The default `demo` profile
starts with both sample listings, serves prices from memory, and stores
watchlist changes in the HTTP session. The demo runs without a database
or an API token. The chart loads Chart.js from jsDelivr in the browser.

## Run with PostgreSQL

Start PostgreSQL 17 with Docker Compose and activate the `postgres` profile:

```bash
docker compose up -d --wait
./mvnw spring-boot:run -Dspring-boot.run.profiles=postgres
```

Flyway creates the tables and loads the sample closing prices. The
watchlist is shared by browsers connected to the same database and
starts empty on a fresh database.

| Setting | Local default | Environment variable |
| --- | --- | --- |
| JDBC URL | `jdbc:postgresql://127.0.0.1:5433/market_watchlist` | `MARKET_WATCHLIST_DB_URL` |
| User | `market_watchlist` | `MARKET_WATCHLIST_DB_USER` |
| Password | `market_watchlist_dev` | `MARKET_WATCHLIST_DB_PASSWORD` |

Run `docker compose down` to stop and remove the database container.
The `postgres_data` volume preserves the database for the next start.

## Import real closing prices

Create an [EODHD account](https://eodhd.com/register) and copy the API token
from its dashboard. Start PostgreSQL:

```bash
docker compose up -d --wait
```

In Git Bash, read the token into the current shell and start Spring Boot
with both profiles:

```bash
read -rsp 'EODHD API token: ' EODHD_API_TOKEN
printf '\n'
export EODHD_API_TOKEN
./mvnw spring-boot:run -Dspring-boot.run.profiles=postgres,eodhd
```

Open [Market Watchlist](http://127.0.0.1:8080/) and select **Import closing
prices** in the header. This link is available when both `postgres` and
`eodhd` are active. The initial import catalog contains `VUAA.XETRA`, the
EUR listing of Vanguard's S&P 500 UCITS ETF on Xetra.

On the import page, select **Import closing prices** to download up to
365 days of daily closes ending yesterday UTC. The page shows the number
of stored closes and the latest saved close. Select **Back to watchlist**
to return to the home page.

Opening or refreshing the import page reads PostgreSQL. Submitting the
form can make one EODHD request. The importer allows one successful
import per listing per UTC day, waits one minute between attempts for
the same listing, and allows up to 20 total attempts per UTC day. These
safeguards apply to a running application instance and reset when it
restarts. Requests made outside the app count toward the provider's
quota for the same token.

PostgreSQL keeps one close per ticker, exchange, and trading date.
After stopping Spring Boot, clear the token with `unset EODHD_API_TOKEN`.

## Tests

Run the build and tests without PostgreSQL or an EODHD token:

```bash
./mvnw verify
```

To run the repository integration tests against the local PostgreSQL instance:

```bash
docker compose up -d --wait
./mvnw -Dwatchlist.postgres.test=true '-Dtest=PostgresWatchlistStoreTest,PostgresClosingPriceRepositoryTest' test
```

The EODHD client tests simulate HTTP responses. The import service tests
cover repeat submissions, independent listings, retries, and the shared
daily limit.

## Architecture

Market Watchlist is a single Spring Boot application. Spring MVC handles HTTP
requests, Thymeleaf renders HTML on the server, and Chart.js draws the price
chart in the browser.

```mermaid
flowchart LR
    Browser[Browser and Chart.js]

    subgraph App[Spring Boot application]
        Home[Watchlist controller]
        Views[Thymeleaf templates]
        Catalog[Sample quote catalog]
        Indicators[Indicator calculations]
        Session[Session watchlist]
        WatchlistRepository[JDBC watchlist repository]
        PriceRepository[JDBC closing price repository]
        ImportController[Import controller]
        ImportCatalog[Import listing catalog]
        ImportService[Closing price import service]
        Client[EODHD client]
        Migrations[Flyway migrations and sample data]
    end

    DB[(PostgreSQL)]
    EODHD[EODHD API]

    Browser -->|Read watchlist| Home
    Browser -->|Open import page or submit form| ImportController
    Home --> Views
    ImportController --> Views
    Views -->|Rendered pages| Browser
    Home --> Catalog
    Home --> Indicators
    Home --> Session
    Home --> WatchlistRepository
    Home --> PriceRepository
    ImportController -->|Resolve selected listing| ImportCatalog
    ImportController --> ImportService
    ImportService -->|Fetch closing prices| Client
    ImportService -->|Read and save closing prices| PriceRepository
    Client --> EODHD
    WatchlistRepository --> DB
    PriceRepository --> DB
    Migrations --> DB
```

Schema migrations live in `src/main/resources/db/migration/`.
The `postgres` profile also loads sample data from `src/main/resources/db/demo/`.
Repositories load their queries from `src/main/resources/sql/` at startup.

Closing prices are stored independently of watchlist membership. Removing a
listing from the watchlist leaves its historical prices available.

## Roadmap

1. Show imported VUAA data in the watchlist and price chart.
2. Add more index-tracking ETFs and weekly moving averages.
3. Refresh historical prices on a schedule within the provider's daily limit.