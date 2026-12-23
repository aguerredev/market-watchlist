package io.github.aguerredev.market_watchlist.vanguard;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

public final class VanguardProductPage {

    private static final String UK_HOST = "www.vanguard.co.uk";
    private static final String GLOBAL_HOST = "global.vanguard.com";
    private static final String PRODUCT_SEGMENT = "[A-Za-z0-9-]{1,140}";
    private static final Pattern UK_PATH = Pattern.compile(
            "/professional/product/etf/equity/([0-9]{1,10})/" + PRODUCT_SEGMENT + "/?");
    private static final Pattern GLOBAL_PATH = Pattern.compile(
            "/de-de/investment-products/etf/equities/([0-9]{1,10})/" + PRODUCT_SEGMENT + "/?");
    private static final int TIMEOUT_MILLIS = 8_000;
    private static final int MAX_URL_LENGTH = 2_048;
    private static final int MAX_HTML_BYTES = 2_000_000;

    private VanguardProductPage() {}

    public static boolean supports(String input) {
        try {
            supportedSource(input);
            return true;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    public static Document fetch(URI productPage) throws IOException {
        var source = supportedSource(productPage.toString());
        var connection = openConnection(source);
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

                return Jsoup.parse(
                        new ByteArrayInputStream(html), StandardCharsets.UTF_8.name(), source.toString());
            }
        } finally {
            connection.disconnect();
        }
    }

    static HttpsURLConnection openConnection(URI source) throws IOException {
        var connection = (HttpsURLConnection) source.toURL().openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(TIMEOUT_MILLIS);
        connection.setReadTimeout(TIMEOUT_MILLIS);
        return connection;
    }

    static MarketHistoryRequest marketHistoryRequest(URI productPage) {
        var source = supportedSource(productPage.toString());
        var uk = source.getHost().equals(UK_HOST);
        var path = (uk ? UK_PATH : GLOBAL_PATH).matcher(source.getRawPath());
        if (!path.matches()) {
            throw new IllegalArgumentException("The product URL does not identify a Vanguard fund");
        }

        return new MarketHistoryRequest(
                URI.create("https://" + source.getHost() + "/gpx/graphql"), uk ? "uk2" : "de7", path.group(1));
    }

    record MarketHistoryRequest(URI endpoint, String consumerId, String fundId) {}

    public static URI supportedSource(String input) {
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
}
