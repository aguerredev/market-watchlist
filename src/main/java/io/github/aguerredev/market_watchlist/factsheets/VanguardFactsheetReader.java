package io.github.aguerredev.market_watchlist.factsheets;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;

import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet.CountryAllocation;
import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet.CountryWeight;
import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet.CurrencyHedge;
import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet.Distribution;
import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet.HoldingsConcentration;
import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet.Replication;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Service;

@Service
public class VanguardFactsheetReader implements EtfFactsheetReader {

    private static final String UK_HOST = "www.vanguard.co.uk";
    private static final String GLOBAL_HOST = "global.vanguard.com";
    private static final String PRODUCT_SEGMENT = "[A-Za-z0-9-]{1,140}";
    private static final Pattern UK_PATH = Pattern.compile(
            "/professional/product/etf/equity/[0-9]{1,10}/" + PRODUCT_SEGMENT + "/?");
    private static final Pattern GLOBAL_PATH = Pattern.compile(
            "/de-de/investment-products/etf/equities/[0-9]{1,10}/" + PRODUCT_SEGMENT + "/?");
    private static final Pattern ISIN = Pattern.compile("[A-Z]{2}[A-Z0-9]{9}[0-9]");
    private static final Pattern PERCENT = Pattern.compile("([0-9]+(?:[.,][0-9]+)?)\\s*%");
    private static final Pattern ACCUMULATING = Pattern.compile("\\b(?:accumulating|thesaurierend)\\b");
    private static final Pattern DISTRIBUTING = Pattern.compile("\\b(?:distributing|ausschüttend)\\b");
    private static final Pattern CURRENCY_CODE = Pattern.compile("[A-Z]{3}");
    private static final Pattern HEDGED = Pattern.compile("\\b(?:hedged|w\\u00e4hrungsgesichert)\\b");
    private static final Pattern UNHEDGED = Pattern.compile("\\b(?:unhedged|nicht w\\u00e4hrungsgesichert)\\b");
    private static final int MAX_CONCENTRATION_POSITIONS = 10;
    private static final int MAX_DISPLAYED_COUNTRIES = 5;
    private static final DateTimeFormatter UK_HOLDINGS_DATE = DateTimeFormatter
            .ofPattern("'As at' d MMM uuuu", Locale.UK).withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter GERMAN_HOLDINGS_DATE = DateTimeFormatter
            .ofPattern("'Per' d. MMM uuuu", Locale.GERMANY).withResolverStyle(ResolverStyle.STRICT);
    private static final int TIMEOUT_MILLIS = 8_000;
    private static final int MAX_URL_LENGTH = 2_048;
    private static final int MAX_HTML_BYTES = 2_000_000;

    @Override
    public boolean supports(String input) {
        try {
            supportedSource(input);
            return true;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    @Override
    public EtfFactsheet read(String input) throws IOException {
        var source = supportedSource(input);
        var connection = (HttpsURLConnection) source.toURL().openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(TIMEOUT_MILLIS);
        connection.setReadTimeout(TIMEOUT_MILLIS);
        connection.setRequestProperty("Accept", "text/html");

        try {
            var contentType = connection.getContentType();
            if (connection.getResponseCode() != HttpsURLConnection.HTTP_OK || contentType == null
                    || !contentType.toLowerCase(Locale.ROOT).startsWith("text/html")) {
                throw new IOException("Vanguard did not return an ETF product page");
            }

            try (var stream = connection.getInputStream()) {
                var html = stream.readNBytes(MAX_HTML_BYTES + 1);
                if (html.length > MAX_HTML_BYTES) {
                    throw new IOException("The Vanguard product page exceeds the size limit");
                }

                return parse(source, Jsoup.parse(
                        new ByteArrayInputStream(html), StandardCharsets.UTF_8.name(), source.toString()));
            }
        } finally {
            connection.disconnect();
        }
    }

    static URI supportedSource(String input) {
        if (input.length() > MAX_URL_LENGTH) {
            throw new IllegalArgumentException("The product URL is too long");
        }

        var uri = URI.create(input.strip());
        var host = uri.getHost();
        if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null
                || uri.getRawUserInfo() != null || (uri.getPort() != -1 && uri.getPort() != 443)) {
            throw new IllegalArgumentException("A supported HTTPS Vanguard product URL is required");
        }

        var path = uri.getRawPath();
        if (UK_HOST.equalsIgnoreCase(host) && UK_PATH.matcher(path).matches()) {
            return URI.create("https://" + UK_HOST + path);
        }
        if (GLOBAL_HOST.equalsIgnoreCase(host) && GLOBAL_PATH.matcher(path).matches()) {
            return URI.create("https://" + GLOBAL_HOST + path);
        }

        throw new IllegalArgumentException("A supported HTTPS Vanguard product URL is required");
    }

    static EtfFactsheet parse(URI source, Document document) throws IOException {
        var name = Optional.ofNullable(document.selectFirst("h1.h-xxxl"))
                .map(Element::text).filter(text -> !text.isBlank());
        var isin = document.select("meta[name=isin]").attr("content").strip();
        if (name.isEmpty() || !ISIN.matcher(isin).matches()) {
            throw new IOException("Vanguard's ETF name or ISIN was not found");
        }

        var benchmark = fundFact(document, "Benchmark", "Vergleichsindex");
        var replication = switch (fundFact(document, "Investment method", "Anlagemethode")
                .orElse("").toLowerCase(Locale.ROOT)) {
            case "physical", "physisch" -> Replication.PHYSICAL;
            case "synthetic", "synthetisch" -> Replication.SYNTHETIC;
            default -> Replication.UNKNOWN;
        };
        var baseCurrency = Optional.ofNullable(document.selectFirst("[data-search-id=fund-currency]"))
                .map(Element::text).filter(VanguardFactsheetReader::isCurrencyCode);
        var listedCurrencies = tradingCurrencies(document);

        var ongoingCharge = parsePercent(document.select("[data-search-id=ocf]").text());

        var heading = name.orElseThrow();
        var lowerName = heading.toLowerCase(Locale.ROOT);
        var distribution = ACCUMULATING.matcher(lowerName).find() ? Distribution.ACCUMULATING
                : DISTRIBUTING.matcher(lowerName).find() ? Distribution.DISTRIBUTING : Distribution.UNKNOWN;

        var hedge = UNHEDGED.matcher(lowerName).find() ? CurrencyHedge.UNHEDGED
                : HEDGED.matcher(lowerName).find() ? CurrencyHedge.HEDGED : CurrencyHedge.UNKNOWN;

        return new EtfFactsheet(source, heading, isin, benchmark, ongoingCharge, distribution,
                replication, baseCurrency, listedCurrencies, hedge, holdingsConcentration(document),
                countryAllocation(document));
    }

    private static Optional<HoldingsConcentration> holdingsConcentration(Document document) {
        var section = portfolioTable(document, "Holdings details", "Aufschl\u00fcsselung der Positionen");
        if (section.isEmpty()) {
            return Optional.empty();
        }
        var snapshot = section.orElseThrow();
        var table = snapshot.table();
        var weightIndex = columnIndex(table, "% of market value", "% der Assets");
        if (weightIndex < 0) {
            return Optional.empty();
        }

        var rows = table.select("tbody > tr");
        var weights = rows.stream()
                .map(row -> row.childrenSize() > weightIndex && row.selectFirst("th[scope=row]") != null
                        ? parsePercent(row.child(weightIndex).text()) : Optional.<BigDecimal>empty())
                .flatMap(Optional::stream)
                .sorted(Comparator.reverseOrder())
                .toList();
        if (weights.isEmpty() || weights.size() != rows.size()) {
            return Optional.empty();
        }

        var positionCount = Math.min(weights.size(), MAX_CONCENTRATION_POSITIONS);
        var weight = weights.stream().limit(positionCount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return weight.signum() > 0 && weight.compareTo(BigDecimal.ONE) <= 0
                ? Optional.of(new HoldingsConcentration(positionCount, weight, snapshot.asOf()))
                : Optional.empty();
    }

    private static Optional<CountryAllocation> countryAllocation(Document document) {
        var section = portfolioTable(document, "Market allocation", "Marktallokation");
        if (section.isEmpty()) {
            return Optional.empty();
        }
        var snapshot = section.orElseThrow();
        var table = snapshot.table();
        var countryIndex = columnIndex(table, "Country", "Land");
        var weightIndex = columnIndex(table, "Fund", "Fonds");
        if (countryIndex < 0 || weightIndex < 0) {
            return Optional.empty();
        }

        var rows = table.select("tbody > tr");
        var countries = rows.stream()
                .filter(row -> row.childrenSize() > Math.max(countryIndex, weightIndex))
                .flatMap(row -> {
                    var name = row.child(countryIndex).text().strip();
                    return parsePercent(row.child(weightIndex).text())
                            .filter(weight -> !name.isBlank() && weight.compareTo(BigDecimal.ONE) <= 0)
                            .map(weight -> new CountryWeight(name, weight))
                            .stream();
                })
                .toList();
        if (countries.size() != rows.size()) {
            return Optional.empty();
        }

        var largestCountries = countries.stream()
                .filter(country -> country.weight().signum() > 0)
                .sorted(Comparator.comparing(CountryWeight::weight).reversed())
                .limit(MAX_DISPLAYED_COUNTRIES)
                .toList();
        return largestCountries.isEmpty() ? Optional.empty()
                : Optional.of(new CountryAllocation(snapshot.asOf(), largestCountries));
    }

    private static Optional<PortfolioTable> portfolioTable(Document document, String english, String german) {
        return document.select("europe-core-graph-header").stream()
                .filter(header -> {
                    var heading = header.selectFirst("h5");
                    return heading != null && (heading.text().equalsIgnoreCase(english)
                            || heading.text().equalsIgnoreCase(german));
                })
                .findFirst()
                .flatMap(header -> {
                    var table = header.parent().selectFirst("table");
                    return table == null ? Optional.empty()
                            : holdingsDate(header.select(".as-of-date").text())
                                    .map(asOf -> new PortfolioTable(table, asOf));
                });
    }

    private static int columnIndex(Element table, String english, String german) {
        var columns = table.select("thead th");
        return columns.stream()
                .filter(column -> column.text().equalsIgnoreCase(english) || column.text().equalsIgnoreCase(german))
                .findFirst().map(columns::indexOf).orElse(-1);
    }

    private record PortfolioTable(Element table, LocalDate asOf) {}

    private static Optional<LocalDate> holdingsDate(String value) {
        var formatter = value.startsWith("Per ") ? GERMAN_HOLDINGS_DATE : UK_HOLDINGS_DATE;
        try {
            return Optional.of(LocalDate.parse(value, formatter));
        } catch (DateTimeParseException exception) {
            return Optional.empty();
        }
    }

    private static Optional<BigDecimal> parsePercent(String text) {
        var match = PERCENT.matcher(text.replace('\u00a0', ' ').replace('\u202f', ' ').strip());
        return match.matches()
                ? Optional.of(new BigDecimal(match.group(1).replace(',', '.')).movePointLeft(2))
                : Optional.empty();
    }

    private static Optional<String> fundFact(Document document, String englishLabel, String germanLabel) {
        return document.select(".lead").stream()
                .filter(label -> label.text().equalsIgnoreCase(englishLabel)
                        || label.text().equalsIgnoreCase(germanLabel))
                .map(Element::nextElementSibling)
                .filter(value -> value != null && value.hasClass("title"))
                .map(Element::text)
                .filter(text -> !text.isBlank())
                .findFirst();
    }

    private static List<String> tradingCurrencies(Document document) {
        return document.select("p > b").stream()
                .filter(label -> label.text().equalsIgnoreCase("Listed currencies:")
                        || label.text().equalsIgnoreCase("W\u00e4hrungen:"))
                .map(Element::parent)
                .map(Element::ownText)
                .flatMap(value -> Arrays.stream(value.split(",")))
                .map(String::strip)
                .filter(VanguardFactsheetReader::isCurrencyCode)
                .distinct()
                .toList();
    }

    private static boolean isCurrencyCode(String value) {
        return CURRENCY_CODE.matcher(value).matches();
    }
}
