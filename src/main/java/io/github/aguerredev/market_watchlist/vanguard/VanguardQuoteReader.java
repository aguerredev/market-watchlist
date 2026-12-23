package io.github.aguerredev.market_watchlist.vanguard;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Currency;
import java.util.Locale;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Pattern;

import io.github.aguerredev.market_watchlist.quotes.ClosingPrice;
import io.github.aguerredev.market_watchlist.quotes.ExternalQuoteHistory;
import io.github.aguerredev.market_watchlist.quotes.ExternalQuoteReader;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Service;

@Service
public class VanguardQuoteReader implements ExternalQuoteReader {

    private static final Pattern MARKET_PRICE = Pattern.compile(
            "^(?:Market price|Marktpreis)\\s*\\(([A-Z]{3})\\)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern UK_PRICE = Pattern.compile(
            "^\\D*((?:[0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:\\.[0-9]+)?)\\D*$");
    private static final Pattern GERMAN_PRICE = Pattern.compile(
            "^\\D*((?:[0-9]{1,3}(?:\\.[0-9]{3})+|[0-9]+)(?:,[0-9]+)?)\\D*$");
    private static final DateTimeFormatter UK_DATE = DateTimeFormatter.ofPattern("d MMM uuuu", Locale.UK)
            .withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter GERMAN_DATE = DateTimeFormatter.ofPattern("d. MMM uuuu", Locale.GERMANY)
            .withResolverStyle(ResolverStyle.STRICT);

    @Override
    public boolean supports(String url) {
        return VanguardProductPage.supports(url);
    }

    @Override
    public Optional<ExternalQuoteHistory> read(String url) throws IOException {
        var source = VanguardProductPage.supportedSource(url);
        return parse(source, VanguardProductPage.fetch(source)).map(VanguardMarketHistory::extend);
    }

    static Optional<ExternalQuoteHistory> parse(URI source, Document document) {
        var heading = document.select("europe-core-graph-header h5").stream()
                .filter(element -> element.text().equalsIgnoreCase("Historical prices")
                        || element.text().equalsIgnoreCase("Historische Kurse"))
                .findFirst();
        if (heading.isEmpty()) {
            return Optional.empty();
        }
        var table = heading.orElseThrow().parent().parent().selectFirst("table");
        var name = document.select("h1.h-xxxl").text();
        if (table == null || name.isBlank()) {
            return Optional.empty();
        }

        var columns = table.select("thead th");
        var dateColumn = columns.stream()
                .filter(column -> column.text().equalsIgnoreCase("Date") || column.text().equalsIgnoreCase("Date(s)")
                        || column.text().equalsIgnoreCase("Dates") || column.text().equalsIgnoreCase("Daten"))
                .findFirst();
        var marketColumn = columns.stream().filter(column -> MARKET_PRICE.matcher(column.text()).matches()).findFirst();
        if (dateColumn.isEmpty() || marketColumn.isEmpty()) {
            return Optional.empty();
        }

        var dateIndex = columns.indexOf(dateColumn.orElseThrow());
        var marketIndex = columns.indexOf(marketColumn.orElseThrow());
        var german = heading.orElseThrow().text().equalsIgnoreCase("Historische Kurse");
        var currencyMatch = MARKET_PRICE.matcher(marketColumn.orElseThrow().text());
        if (!currencyMatch.matches()) {
            return Optional.empty();
        }

        try {
            var currency = Currency.getInstance(currencyMatch.group(1).toUpperCase(Locale.ROOT));
            var closes = readCloses(table, dateIndex, marketIndex, german);
            return closes.isEmpty() ? Optional.empty()
                    : Optional.of(new ExternalQuoteHistory(source, name, currency, closes.values().stream().toList(), false));
        } catch (IllegalArgumentException | DateTimeParseException exception) {
            return Optional.empty();
        }
    }

    private static TreeMap<LocalDate, ClosingPrice> readCloses(
            Element table, int dateIndex, int marketIndex, boolean german) {
        var closes = new TreeMap<LocalDate, ClosingPrice>();
        for (var row : table.select("tbody > tr")) {
            if (row.childrenSize() <= Math.max(dateIndex, marketIndex)) {
                throw new IllegalArgumentException("The price row is incomplete");
            }

            var priceText = row.child(marketIndex).text();
            var priceMatch = (german ? GERMAN_PRICE : UK_PRICE).matcher(priceText);
            if (!priceMatch.matches() || priceText.contains("-") || priceText.contains("\u2212")) {
                throw new IllegalArgumentException("A market price is missing or invalid");
            }

            var date = LocalDate.parse(row.child(dateIndex).text(), german ? GERMAN_DATE : UK_DATE);
            var number = priceMatch.group(1);
            var price = new BigDecimal(german ? number.replace(".", "").replace(',', '.') : number.replace(",", ""));
            var existing = closes.putIfAbsent(date, new ClosingPrice(date, price));
            if (price.signum() <= 0 || (existing != null && existing.price().compareTo(price) != 0)) {
                throw new IllegalArgumentException("Nonpositive or conflicting market price");
            }
        }
        return closes;
    }
}
