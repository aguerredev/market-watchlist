# Market Watchlist

Market Watchlist is a web app for tracking stocks and ETFs. It shows
price history, daily changes, and moving averages with explanations of
what they suggest about recent price action.

## Version 0.2.0

This release adds ETF discovery through EODHD, incremental and scheduled
closing-price refreshes, weekly moving averages, and a redesigned dashboard.
Search by name, ticker, or ISIN and select the listing with the exchange
and trading currency you want to follow.

The demo includes two sample ETF quotes, `DEMO` (Xetra, EUR) and `DEMO2`
(NYSE Arca, USD). Select a saved listing to see its closing date, latest
close, price history, and available indicators. The chart and indicators
use the same series. Daily change requires two closes, the simple moving
average requires three, and the comparison with the previous average
requires four.

A close above a rising average gives a bullish reading. A close below a
falling average gives a bearish reading. Opposing directions give a mixed
reading. A flat average or a close that matches the average gives a neutral
reading at the displayed price precision.

Imported listings also show 10-week and 40-week simple moving averages. Each
uses the last stored close in each of the most recent consecutive completed
weeks. Calendar weeks start on Monday in UTC. The current week is excluded,
and a missing week breaks the series. The page shows the latest weekly close
used, the percentage distance of the latest daily close from each average,
and a trend reading once a previous weekly average is available. The average
requires 10 or 40 weekly closes, and the trend requires 11 or 41.

The watchlist layout shows the latest close, daily change, and closing date
above the chart. The chart keeps dates sparse and shows a closing price
when you hover or tap. Select **1 month**, **3 months**, or **1 year** to
change the visible history. The 1-year range is selected by default. Dates
are relative to the latest stored close, and range changes use the data
already on the page. Indicators continue to use their full input history.
Enable either moving average above the chart to overlay it. Each line
updates on the last stored close of a completed week, carries that value
forward until the next completed weekly close, and leaves gaps when there
is insufficient consecutive history. Changing the visible range preserves
the selected overlays and their values.
Weekly indicators are shown side by side on wider
screens and stacked on narrow screens.

The 52-week closing range uses stored daily closes from 52 weeks before the
latest stored close through that close, inclusive. It shows the lowest close,
highest close, and the latest close's position between them. The displayed
dates identify the observations used, and the page marks shorter stored
history as partial. The range is based on closing prices.

Use the language links to switch between English and Spanish. The browser
remembers the selected language and keeps the selected listing open.

## Run locally

Requires JDK 21. From the repository root, run:

```bash
./mvnw spring-boot:run
```

Open [localhost:8080](http://localhost:8080/). The default `demo` profile
starts with both sample listings, serves prices from memory, and stores
watchlist changes in the HTTP session. The demo runs without a database
or an API token. The chart loads Chart.js from jsDelivr in the browser.

The shared header links to the watchlist, quote analysis, and ETF explainer
from every page. With the PostgreSQL and EODHD profiles active, it also links
to ETF search and price imports. Language changes keep the current page and
selected listing.

## Explain an ETF

Open **Explain an ETF** and paste a public product URL from Vanguard UK
Professional, Vanguard Germany, or iShares UK. For example, use the
[Vanguard S&P 500 UCITS ETF page](https://www.vanguard.co.uk/professional/product/etf/equity/9694/IE00BFMXXD54)
or the [iShares Core MSCI World UCITS ETF page](https://www.ishares.com/uk/individual/en/products/251882/ishares-msci-world-ucits-etf-acc-fund).
The iShares reader uses published structured fund data and the Key Facts
table. Its available fields include the benchmark, TER, distribution policy,
replication method, and base currency. The quote analysis action can also use saved closing prices for an iShares
listing when PostgreSQL is active. The app matches the issuer's published
ticker, exchange, and trading currency to a registered listing, such as
EUNL on Xetra in EUR. When more than one matches, choose the listing to
analyze. With the PostgreSQL and EODHD profiles active, Quote Analysis
links to ETF search with the ISIN prefilled when no listing matches, or to
price imports with the matching listing selected when its history is empty.
Opening either page makes no EODHD request. When you add a matching listing
from that search, the app opens its price import page. A successful import
returns to the original quote analysis and uses the saved closes of the same
listing. If an import fails, the import page keeps the setup so you can retry.
When several matching listings have saved closes, switch between them from
the analysis page. The chart and indicators use the selected listing's
own history and trading currency, with no new provider calls.

The app reads the fund name, ISIN, benchmark, replication method, base
currency, trading currencies, published ongoing charges, and dividend policy
when the page provides them. The explainer shows currency hedging when the
issuer identifies it in the share-class name. When the issuer publishes dated
holdings weights, the explainer adds the weights of up to ten of the largest
listed positions and shows the count and snapshot date. The number describes
positions as published, so separate share classes can count as separate positions.
When the issuer provides a dated allocation for the full fund, the explainer
shows up to five of its largest geographic weights and their snapshot date.
It displays country labels as published by the issuer.
Explanations are available
in English and Spanish, with a link back to the original page. Missing
values are marked as unavailable. The ETF explainer fetches the issuer page and uses its published benchmark
name to explain recognized indices and return conventions. It works alongside
EODHD search and imports with both profiles, and it also works independently
of EODHD and PostgreSQL in demo mode.

## Analyze a quote from a URL

Open **Analyze a quote** and paste a public Vanguard UK Professional or
Vanguard Germany ETF product page, such as the VUAA page linked above.
The app reads the dated **Market price** column and its trading currency
from the historical prices table. A result in either view can open the other
view with the same product URL. Quote Analysis then requests the extended market price
series used by the issuer site. It uses that series when exactly one listing
matches the currency, dates, and closing prices from the page. If the extended
data is unavailable or the match is ambiguous, the app keeps the public table.
The page displays the latest close, a chart, and the 10- and 40-week moving
averages when enough consecutive completed weeks are available. A short
table still produces a chart and shows how many weeks are available.
The 52-week closing range shows the highest and lowest closes within the
window, the dates covered, and the latest close's position between those
endpoints. That position expresses distance through the range. When there
are fewer than 52 weeks of available prices, the range uses the shorter history.

Price returns for 1 month, 3 months, and 1 year compare the latest close
with the last available close on or before each period's start date. The
page shows both closing dates and marks periods with insufficient history.
Price return excludes cash distributions. The same three periods show
maximum drawdown, the largest percentage drop from a closing high to a later
close in that window. The page shows the peak and trough dates when a drop
occurred. Selecting a chart range starts at the same close used for its
period return and marks the peak and trough when that period had a drawdown.

The analysis stays in the user session and runs without PostgreSQL or
EODHD. The source determines the history length and the currency, so the same
fund can show a different listing currency on the two supported sites.

## Run with PostgreSQL

Start PostgreSQL 17 with Docker Compose and activate the `postgres` profile:

```bash
docker compose up -d --wait
./mvnw spring-boot:run -Dspring-boot.run.profiles=postgres
```

Flyway creates the tables and loads the sample closing prices. The
watchlist is shared by browsers connected to the same database and
starts empty on a fresh database.

Use **Available quotes** to add a stored listing. The watchlist reads imported
prices from PostgreSQL, so opening the chart uses no EODHD calls and requires
no API token. Listings without stored prices display an empty history.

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

Open [Market Watchlist](http://127.0.0.1:8080/) and select **Find ETFs**.
Enter a ticker, name, or ISIN, then select **Search**. Choose a result
using its exchange and currency. Adding a result saves its listing details
and adds it to the watchlist. Open the listing and select **Import closing
prices** to request up to 365 days of closes ending yesterday UTC. Once you
have history, **Refresh closing prices** requests only the range from the
last saved date through yesterday UTC, within the same 365-day window.
The refresh includes the last saved close so PostgreSQL can apply any
correction without creating a duplicate. The separate import page also
offers both actions.

Searching EODHD and importing closes cost one request each and share an
in-memory budget of 20 attempts per UTC day per running app instance.
Reloading pages, adding search results, and reusing the latest successful
search in the same session use no EODHD requests. The importer allows one
successful import per listing per day and waits one minute between attempts
for the same listing. EODHD also counts requests made outside the app.

PostgreSQL keeps one close per ticker, exchange, and trading date.
After stopping Spring Boot, clear the token with `unset EODHD_API_TOKEN`.

## Scheduled refresh

Automatic refresh is off by default. Enable it when starting with both
`postgres` and `eodhd` profiles. The scheduler checks followed real ETF
listings at 07:00 UTC from Tuesday through Saturday, after the usual Monday
through Friday trading sessions. Keep the application running at the scheduled
time. The job uses the same incremental refresh and EODHD request budget as
manual actions. It stops starting new refreshes after the shared budget is
exhausted.

```bash
export MARKET_WATCHLIST_REFRESH_ENABLED=true
./mvnw spring-boot:run -Dspring-boot.run.profiles=postgres,eodhd
```

Set `MARKET_WATCHLIST_REFRESH_CRON` to override the UTC schedule. For a short
local test, set it to `0 * * * * *` for one run per minute. After one
successful refresh for a listing on a UTC day, subsequent runs for that
listing use no API calls while the same application instance stays up.
The logs report the result for each listing. Unset the override after testing.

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
daily limit. The home controller tests cover listing selection and the
values available with zero to four closing prices.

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
        SampleCatalog[Sample listings]
        ImportCatalog[Import listing catalog]
        Indicators[Indicator calculations]
        Session[Session watchlist]
        WatchlistRepository[JDBC watchlist repository]
        PriceRepository[JDBC closing price repository]
        Search[ETF search controller and client]
        ImportController[Import controller]
        ImportService[Closing price import service]
        Client[EODHD client]
        Migrations[Flyway migrations and sample data]
    end

    DB[(PostgreSQL)]
    EODHD[EODHD API]

    Browser -->|View and edit watchlist| Home
    Browser -->|Search and add ETFs| Search
    Browser -->|Submit import form| ImportController
    Search --> Views
    Search --> EODHD
    Search --> ImportCatalog
    Home --> Views
    ImportController --> Views
    Views -->|Rendered pages| Browser
    Home --> SampleCatalog
    Home --> ImportCatalog
    Home --> Indicators
    Home --> Session
    Home --> WatchlistRepository
    Home -->|Read stored closes| PriceRepository
    ImportCatalog --> DB
    ImportController --> ImportCatalog
    ImportController --> ImportService
    ImportService -->|Fetch closes| Client
    ImportService -->|Save closes| PriceRepository
    Client --> EODHD
    WatchlistRepository --> DB
    PriceRepository --> DB
    Migrations --> DB
```

Schema migrations live in `src/main/resources/db/migration/`.
The live watchlist lists registered ETFs. The optional demo uses fictitious
listings, and the original seed migration remains available for existing
PostgreSQL databases.
Repositories load their queries from `src/main/resources/sql/` at startup.

Closing prices are stored independently of watchlist membership. Removing a
listing from the watchlist leaves its historical prices available.
