# Market Watchlist

Market Watchlist is a web app for tracking stocks and ETFs. Its goal is to
show price history, daily changes, and indicators such as moving averages,
with a short explanation of what each indicator measures.

## Current status

The home page displays a sample ETF quote and an interactive chart of five
daily closing prices. The latest close, daily change, and simple moving
average all come from the same price series.

The daily change compares the last two closes. A move from EUR 100.00 to
EUR 102.50 gives a daily change of +2.50%. The 3-session simple moving
average uses the last three closes and gives EUR 100.58 for the sample
series. The quote explains where the latest close sits relative to that
average and how quickly a short window responds to new prices.

Use the language links in the header to switch between English and Spanish.
The browser remembers your choice. The quote and chart format values for
the selected locale.

## Run locally

Requires JDK 21. From the repository root, run:

```bash
./mvnw spring-boot:run
```

Open [localhost:8080](http://localhost:8080/) to see the sample quote and chart.
The chart loads Chart.js from jsDelivr and requires an internet connection
in the browser.

## Tests

Run the build and tests from the repository root:

```bash
./mvnw verify
```

The indicator unit tests cover positive, negative, and unchanged daily
moves, a zero previous close, moving average windows, and invalid periods.

## Architecture

Market Watchlist is a single Spring Boot application. Spring MVC handles
web requests, Thymeleaf renders HTML on the server, and Chart.js draws
the price chart in the browser.

The diagram shows the planned architecture.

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
    Provider --> API
    Storage --> DB
```

### Responsibilities

- **Web** handles requests and prepares the data displayed on each page.
  Thymeleaf renders that data and uses translation files for interface text.
  Chart.js displays the price history in the browser.
- **Quote service** coordinates fetching and storing prices for a listing.
  The app identifies a listing by its ticker and exchange and records its
  trading currency.
- **Indicator calculations** take prices as input and return values such as
  daily changes and moving averages. Unit tests exercise these calculations
  directly with sample prices.
- **Market data client** retrieves historical prices and converts the
  provider's response into the app's quote format.
- **Persistence** stores watchlist entries and historical prices in PostgreSQL.

## Roadmap

1. Add a watchlist for selecting which quotes to follow.
2. Persist watchlist entries and price history.
3. Connect a market data provider and keep a demo mode that runs without an API key.