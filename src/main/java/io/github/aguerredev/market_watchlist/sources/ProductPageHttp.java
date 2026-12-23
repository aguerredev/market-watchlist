package io.github.aguerredev.market_watchlist.sources;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

/** HTTP transport for URLs already validated by a source adapter. */
public final class ProductPageHttp {

    private static final int TIMEOUT_MILLIS = 8_000;

    private ProductPageHttp() {}

    public static Document fetch(URI source, int maxBytes) throws IOException {
        var connection = openConnection(source);
        connection.setRequestProperty("Accept", "text/html");

        try {
            var contentType = connection.getContentType();
            if (connection.getResponseCode() != HttpsURLConnection.HTTP_OK || contentType == null
                    || !contentType.toLowerCase(Locale.ROOT).startsWith("text/html")) {
                throw new IOException("The issuer did not return a product page");
            }

            try (var stream = connection.getInputStream()) {
                var html = stream.readNBytes(maxBytes + 1);
                if (html.length > maxBytes) {
                    throw new IOException("The issuer product page exceeds the size limit");
                }
                return Jsoup.parse(
                        new ByteArrayInputStream(html), StandardCharsets.UTF_8.name(), source.toString());
            }
        } finally {
            connection.disconnect();
        }
    }

    public static HttpsURLConnection openConnection(URI source) throws IOException {
        if (!"https".equalsIgnoreCase(source.getScheme())) {
            throw new IllegalArgumentException("The product page must use HTTPS");
        }
        var connection = (HttpsURLConnection) source.toURL().openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(TIMEOUT_MILLIS);
        connection.setReadTimeout(TIMEOUT_MILLIS);
        return connection;
    }
}
