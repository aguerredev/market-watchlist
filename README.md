# Market Watchlist

Market Watchlist is a web app for tracking stocks and ETFs. Its goal is to
show price history, daily changes, and indicators such as moving averages,
with a short explanation of what each indicator measures.

## Current status

The home page displays a sample ETF quote. A Spring MVC controller supplies
the sample data, and Thymeleaf renders the page.

Use the language links in the header to switch between English and Spanish.
The browser remembers your choice, and prices and percentages follow the
selected locale.

The app calculates the daily change by subtracting the previous close from
the latest close and dividing the difference by the previous close. For
example, a move from EUR 100.00 to EUR 102.50 is a daily change of +2.50%.

## Run locally

Requires JDK 21. From the repository root, run:

```bash
bash ./mvnw spring-boot:run
```

Open [localhost:8080](http://localhost:8080/) to see the sample quote.

## Architecture

Market Watchlist is a single Spring Boot application. Spring MVC handles
web requests, Thymeleaf renders HTML on the server, and JavaScript can add
interactive charts to those pages.

The diagram shows the planned architecture.

```mermaid
flowchart LR
    Browser[Browser]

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
    Views -->|Rendered HTML| Browser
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
- **Quote service** coordinates fetching and storing prices for a listing.
  The app identifies a listing by its ticker and exchange and records its
  trading currency.
- **Indicator calculations** take prices as input and return values such as
  daily changes and moving averages. They can be tested with sample prices
  without starting Spring or connecting to a provider or database.
- **Market data client** retrieves historical prices and converts the
  provider's response into the app's quote format.
- **Persistence** stores watchlist entries and historical prices in PostgreSQL.

## Roadmap

1. Display a price history chart.
2. Add the first moving average and explain how to read it.
3. Save watchlist entries and price history.
4. Connect a market data provider and keep a demo mode that runs without an API key.