# Market Watchlist

Market Watchlist is a Spring Boot web app for following ETFs and understanding
their prices and fund facts. It combines a watchlist, an ETF explainer, and
quote analysis. The UI is available in English and Spanish.

## Version 0.3.0

- Explain ETF facts from Vanguard and iShares product pages, including the
  benchmark, ongoing charges, dividend policy, and portfolio information
  when available.
- Analyze closing prices with a chart, 10- and 40-week moving averages,
  a 52-week range, price returns, and maximum drawdowns.
- Use saved PostgreSQL prices for iShares listings. Register and import a
  matching listing from the analysis and return to it after the import.
- Switch between saved listings for the same ETF without another EODHD request.

## Run locally

Requires JDK 21. From the repository root, run:

```bash
./mvnw spring-boot:run
```

Open [localhost:8080](http://localhost:8080/). The default `demo` profile
starts with both sample listings, serves prices from memory, and stores
watchlist changes in the HTTP session. The demo runs without a database
or an API token. The chart loads Chart.js from jsDelivr in the browser.
The app versions stylesheet URLs by content, so a normal page reload after
restarting with an updated stylesheet picks up the new CSS.

The shared header links to the watchlist, quote analysis, and ETF explainer
from every page. With the PostgreSQL and EODHD profiles active, it also links
to ETF search and price imports. Language changes keep the current page and
selected listing.

1. In [Explain an ETF](http://localhost:8080/factsheets), paste the
   [iShares Core MSCI World UCITS ETF product URL](https://www.ishares.com/uk/individual/en/products/251882/ishares-msci-world-ucits-etf-acc-fund).
   The explainer shows the benchmark, expenses, dividend policy, and other
   fields read from the issuer page.
2. In [Analyze a quote](http://localhost:8080/quote-analysis), paste the
   [Vanguard S&P 500 UCITS ETF product URL](https://global.vanguard.com/de-de/investment-products/etf/equities/9694/sp-500-ucits-etf-usd-accumulating).
   Choose a chart range and try the moving-average overlays. The issuer page
   and Chart.js require internet access. This walkthrough uses no EODHD token.

## Explain an ETF

The explainer accepts public product pages from Vanguard UK Professional,
Vanguard Germany, and iShares UK. It displays the fund name, ISIN, benchmark,
replication method, base and trading currencies, ongoing charges, dividend
policy, and hedging when the source provides those fields. The page
groups those values under fund details, costs and currencies, and portfolio
exposure. Open each group's explanation for definitions and examples.
The explainer also links to the issuer's original product page.

The concentration figure adds the published weights of up to ten of the
largest positions and shows the number of positions and snapshot date.
Separate share classes can count as separate positions. When the issuer
provides a dated country breakdown for the full fund, the explainer shows
up to five of its largest country weights, sorted the same way across
supported sources. The values come from the fund-level exposure breakdown
and retain the original percentages. For iShares pages with a dated
fund-level sector breakdown, it also shows up to five of the largest sector
weights alongside the issuer's snapshot date. Missing fields are marked as
unavailable.

## Compare two ETFs

Open **Compare ETFs** and paste two supported issuer product URLs. From a
factsheet, **Compare with another ETF** fills the first URL and focuses the
second field. The app reads the two URLs when you submit the comparison. The table
compares their benchmark, ongoing charges, dividend policy, replication
method, and base currency. Unavailable fields are marked in each column,
and the fund names link to the original issuer pages. The comparison works
without PostgreSQL or an EODHD token.

Copy the address of **Shareable link** to reopen the same ETF pair in another
browser. Opening it fetches the issuer pages again and restores selected listings
by symbol when the receiving app instance has their saved price history.
If a requested listing is unavailable, the page shows a message and uses the
default selection for that fund when possible. Links without listing symbols
use the default selections.

The ongoing-cost comparison estimates the annual difference in published
OCF/TER per 1,000 invested in the same currency. It assumes the investment
value stays constant and excludes brokerage fees, bid-ask spreads, and taxes.

Geographic exposure combines up to five leading countries per fund and
shows each issuer's snapshot date. A missing value means the country was
not reported separately. An explicit zero remains visible. Sector exposure
uses the same rules for the largest sectors and retains their published labels.
For each fund with at least three reported sectors with positive weights,
the comparison identifies its largest sector and shows the combined weight
of its three largest sectors. The summaries appear side by side, with a
message when a fund has insufficient published sector data. This helps
explain how much of each fund is exposed to a few industries.

Shared top holdings compares up to ten of the largest published positions
per fund and shows the weights, counts, and snapshot dates. It matches unique
names after normalizing case, whitespace, and common company suffixes. The
table covers only the positions reviewed. It uses dated positions published
on supported product pages or through the public data used by their holdings tables.

The ETF allocation simulator starts at 50/50. Adjust the first ETF's share
to see the weighted annual ongoing charge and the combined portfolio weight
of each shared holding, country, and sector. The country and sector tables
retain the issuer dates and the leading categories from the comparison. A
combined weight requires a published value from both funds, and a published
zero is included in the calculation. The simulator includes a worked example in English
and Spanish. A holding with weights of 8% and 4%
has a combined weight of 6.4% in a 60/40 mix. The holdings estimate covers
only matches in the published top positions. Updating the allocation reuses
the loaded comparison and makes no additional requests to the issuer or
EODHD. A new comparison starts with the default allocation.

The allocation mix shows a hypothetical price return and maximum drawdown
alongside the two ETFs. Each period starts at the selected allocation and
holds the initial positions without rebalancing. Changing the chart range
applies the same allocation at the beginning of the new range.

The price-return table uses issuer history when available, or matching listings
with saved closes in PostgreSQL. If several are available, choose the
listings to compare in the price-return section. Both series must use the
same trading currency. Returns for 1 month, 3 months, and 1 year use the
latest shared closing date and the last shared close on or before each
period's start. The chart starts both ETFs and their allocation mix at 100 on that same close for
each available range. The table also shows each ETF's largest decline between
an earlier closing high and a later shared close, with the peak and trough
dates when a decline occurred. Cash distributions are excluded. The comparison makes no
EODHD requests.

## Analyze a quote from a URL

The analysis opens with the selected quote, latest close, and price chart.
Period returns and drawdowns sit below the chart, followed by the weekly
moving averages and 52-week range. Use **Analyze another URL** to start a new
analysis from the same page.

**Vanguard.** Paste a supported product page. The app reads the dated
**Market price** column and its trading currency. It uses the issuer's
extended history when a single listing matches the dates, prices, and
currency in the table. The table supplies the shorter series if the
extended history is unavailable or the match is ambiguous. This works
without PostgreSQL or EODHD.

**iShares.** Start with the same product URL you used for the explainer.
Quote Analysis matches the issuer's ticker, exchange, and trading currency to
a saved listing, such as **EUNL.XETRA** for iShares Core MSCI World. If you
have also saved and imported **IWDA.AS**, you can switch between those
listings in the analysis. Each chart uses the selected listing's own
closes and currency.

To set up an iShares listing, run with [PostgreSQL and EODHD](#import-real-closing-prices).
If the app finds no matching listing, use **Find this ETF by ISIN** to open
search with the ISIN prefilled. Register a matching result, then import its
closing prices. If the listing already exists, **Open price imports** goes
directly to that listing. After a successful import, the app returns to the
original analysis. Opening these links and switching between saved listings
uses no EODHD calls. Searches and imports run when submitted.

## Price indicators

- **Daily change and short moving average.** The watchlist needs two closes
  for daily change, three for the 3-session average, and four to compare the
  latest average with the previous one.
- **Weekly moving averages.** The 10- and 40-week averages use the last
  available close from each consecutive completed week, starting on Monday
  in UTC. A missing week breaks the series. A trend reading requires one
  extra week to compare the current average with the previous one. A close
  above a rising average suggests bullish price action. A close below a
  falling average suggests bearish price action. Opposing directions give a
  mixed reading. A flat average or an equal close gives a neutral reading
  at the displayed precision.
- **52-week closing range.** The range shows the highest and lowest closes
  within 52 weeks of the latest close and the latest close's position between
  those values. The page shows the dates used and labels shorter histories.
- **Period returns and drawdowns.** Quote Analysis evaluates 1 month,
  3 months, and 1 year. Price return compares the latest close with the last
  available close on or before the start date and excludes cash
  distributions. Maximum drawdown is the largest drop between an earlier
  closing high and a later close within the period. The chart marks those
  dates when a drawdown occurred.

The chart defaults to **1 year**. Each range is anchored on the latest
close. Range changes reuse the data already on the page and preserve the
selected overlays. Weekly overlays update on the last available close of a
completed week, carry that average forward to the next weekly close, and
leave gaps when history is insufficient.

## Run with PostgreSQL

Start PostgreSQL 17 with Docker Compose and activate the `postgres` profile:

```bash
docker compose up -d --wait
./mvnw spring-boot:run -Dspring-boot.run.profiles=postgres
```

Flyway creates the tables. The live watchlist is shared by browsers
connected to the same database and starts empty on a fresh database.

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
values available with zero to four closing prices. Quote analysis tests
cover issuer parsing, range calculations, and the saved-listing setup and
switching flows.

## Architecture

Market Watchlist is a single Spring Boot application. Spring MVC handles HTTP
requests, Thymeleaf renders HTML on the server, and Chart.js draws the price
chart in the browser.

```mermaid
flowchart LR
    Browser[Browser and Chart.js]

    subgraph App[Spring Boot application]
        Home[Watchlist controller]
        Factsheets[ETF explainer]
        QuoteAnalysis[Quote analysis]
        IssuerReaders[Issuer page readers]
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
    Issuers[Vanguard and iShares]

    Browser -->|View and edit watchlist| Home
    Browser -->|Submit product URL| Factsheets
    Browser -->|Analyze prices| QuoteAnalysis
    Factsheets --> IssuerReaders
    Factsheets --> Views
    QuoteAnalysis --> IssuerReaders
    QuoteAnalysis --> ImportCatalog
    QuoteAnalysis --> PriceRepository
    QuoteAnalysis --> Indicators
    QuoteAnalysis --> Views
    IssuerReaders -->|Read issuer facts or history| Issuers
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
