package io.github.aguerredev.market_watchlist.factsheets;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet.CurrencyHedge;
import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet.Distribution;
import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet.Listing;
import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet.Replication;
import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet.SectorAllocation;
import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet.SectorWeight;
import io.github.aguerredev.market_watchlist.sources.ProductPageHttp;
import io.github.aguerredev.market_watchlist.sources.StructuredFundData;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Service;

@Service
public class ISharesFactsheetReader implements EtfFactsheetReader {

    private static final String HOST = "www.ishares.com";
    private static final Pattern PRODUCT_PATH = Pattern.compile(
            "/uk/individual/en/products/[0-9]{1,10}/[A-Za-z0-9-]{1,160}/?");
    private static final Pattern ISIN = Pattern.compile("[A-Z]{2}[A-Z0-9]{9}[0-9]");
    private static final Pattern CURRENCY = Pattern.compile("[A-Z]{3}");
    private static final Pattern TER = Pattern.compile("([0-9]+(?:\\.[0-9]+)?)\\s*%?");
    private static final DateTimeFormatter EXPOSURE_DATE = DateTimeFormatter.ofPattern("d/MMM/uuuu", Locale.UK)
            .withResolverStyle(ResolverStyle.STRICT);
    private static final Pattern SECTOR_PERCENT = Pattern.compile("[0-9]+(?:\\.[0-9]+)?");
    private static final int MAX_URL_LENGTH = 2_048;
    private static final int MAX_HTML_BYTES = 5_000_000;

    @Override
    public boolean supports(String url) {
        try {
            supportedSource(url);
            return true;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    @Override
    public EtfFactsheet read(String url) throws IOException {
        var source = supportedSource(url);
        return parse(source, ProductPageHttp.fetch(source, MAX_HTML_BYTES));
    }

    static URI supportedSource(String url) {
        if (url.length() > MAX_URL_LENGTH) {
            throw new IllegalArgumentException("The product URL is too long");
        }

        var source = URI.create(url.strip());
        if (!"https".equalsIgnoreCase(source.getScheme()) || !HOST.equalsIgnoreCase(source.getHost())
                || source.getRawUserInfo() != null || (source.getPort() != -1 && source.getPort() != 443)
                || !PRODUCT_PATH.matcher(source.getRawPath()).matches()) {
            throw new IllegalArgumentException("A supported HTTPS iShares UK product URL is required");
        }
        return URI.create("https://" + HOST + source.getRawPath());
    }

    static EtfFactsheet parse(URI source, Document document) throws IOException {
        var structured = StructuredFundData.from(document);
        var name = structured.flatMap(StructuredFundData::name).or(() -> text(document, "h1.product-title"));
        var isin = fact(document, "isin").filter(ISIN.asMatchPredicate());
        if (name.isEmpty() || isin.isEmpty()) {
            throw new IOException("The ETF name or ISIN was not found on the iShares product page");
        }

        var benchmark = structured.flatMap(fund -> fund.value("Benchmark Index"))
                .or(() -> fact(document, "indexSeriesName"));
        var charge = structured.flatMap(fund -> fund.value("Total Expense Ratio")).flatMap(ISharesFactsheetReader::charge)
                .or(() -> fact(document, "emeaMgt").flatMap(ISharesFactsheetReader::charge));
        var distribution = switch (fact(document, "useOfProfitsCode").orElse("")) {
            case "Accumulating" -> Distribution.ACCUMULATING;
            case "Distributing" -> Distribution.DISTRIBUTING;
            default -> Distribution.UNKNOWN;
        };
        var replication = switch (fact(document, "productStructure").orElse("")) {
            case "Physical" -> Replication.PHYSICAL;
            case "Synthetic" -> Replication.SYNTHETIC;
            default -> Replication.UNKNOWN;
        };
        var baseCurrency = fact(document, "baseCurrencyCode").filter(CURRENCY.asMatchPredicate());

        return new EtfFactsheet(source, name.orElseThrow(), isin.orElseThrow(), benchmark, charge,
                distribution, replication, baseCurrency, List.of(), CurrencyHedge.UNKNOWN,
                Optional.empty(), Optional.empty(), sectorAllocation(document), listings(document));
    }

    private static Optional<SectorAllocation> sectorAllocation(Document document) {
        var panel = document.getElementById("tabpanel-exposureBreakdowns-sector");
        if (panel == null) {
            return Optional.empty();
        }

        var dateLabel = panel.select("div").stream()
                .filter(element -> element.ownText().equalsIgnoreCase("% of Market Value as of"))
                .findFirst();
        var date = dateLabel.map(Element::nextElementSibling).map(Element::text);
        if (date.isEmpty()) {
            return Optional.empty();
        }

        var sectors = new ArrayList<SectorWeight>();
        for (var row : panel.select("table[data-id=exposurebreakdowns-sector-table] tbody tr")) {
            var name = row.select("td.colType").text();
            var value = row.select("td.colFund").text();
            if (name.isBlank() || !SECTOR_PERCENT.matcher(value).matches()) {
                return Optional.empty();
            }
            var weight = new BigDecimal(value).movePointLeft(2);
            if (weight.compareTo(BigDecimal.ONE) > 0) {
                return Optional.empty();
            }
            if (weight.signum() > 0) {
                sectors.add(new SectorWeight(name, weight));
            }
        }

        if (sectors.isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.of(new SectorAllocation(LocalDate.parse(date.orElseThrow(), EXPOSURE_DATE), sectors));
        } catch (DateTimeParseException exception) {
            return Optional.empty();
        }
    }

    private static List<Listing> listings(Document document) {
        return document.select("table[data-id=listings-table] tbody tr").stream()
                .flatMap(row -> {
                    var ticker = row.select("td.colTicker").text();
                    var exchange = row.select("td.colExchange").text();
                    var currency = row.select("td.colCurrencyCode").text();
                    return ticker.isBlank() || exchange.isBlank() || !CURRENCY.matcher(currency).matches()
                            ? Stream.<Listing>empty()
                            : Stream.of(new Listing(ticker, exchange, currency));
                })
                .distinct()
                .toList();
    }

    private static Optional<String> fact(Document document, String field) {
        return text(document, "td[data-id=keyFundFacts-" + field + "-data]");
    }

    private static Optional<String> text(Document document, String selector) {
        return Optional.ofNullable(document.selectFirst(selector)).map(Element::text).filter(value -> !value.isBlank());
    }

    private static Optional<BigDecimal> charge(String value) {
        var match = TER.matcher(value.strip());
        return match.matches() ? Optional.of(new BigDecimal(match.group(1)).movePointLeft(2)) : Optional.empty();
    }
}
