package io.github.aguerredev.market_watchlist.quotes.eodhd;

import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

public final class EodhdEtfSearchClient {

    private static final String BASE_URL = "https://eodhd.com";
    private static final String SEARCH_PATH = "/api/search/{query}";
    private static final String ETF = "ETF";
    private static final int RESULT_LIMIT = 15;
    private static final Pattern CODE = Pattern.compile("[A-Z0-9._-]{1,32}");

    private static final ParameterizedTypeReference<List<SearchRow>> RESPONSE_TYPE =
            new ParameterizedTypeReference<>() {
            };

    private final RestClient client;
    private final String token;

    public EodhdEtfSearchClient(RestClient.Builder builder, String token) {
        this.client = builder.baseUrl(BASE_URL).build();
        this.token = token;
    }

    public List<ImportableListing> search(String query) {
        List<SearchRow> rows;
        try {
            rows = client.get()
                    .uri(uri -> uri.path(SEARCH_PATH)
                            .queryParam("api_token", "{token}")
                            .queryParam("type", "etf")
                            .queryParam("limit", RESULT_LIMIT)
                            .queryParam("fmt", "json")
                            .build(query, token))
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(RESPONSE_TYPE);
        } catch (RestClientException exception) {
            throw new IllegalStateException("Could not search EODHD for ETF listings");
        }

        if (rows == null) {
            throw new IllegalStateException("EODHD returned an empty search response body");
        }

        return rows.stream()
                .filter(Objects::nonNull)
                .map(SearchRow::toListing)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record SearchRow(
            @JsonProperty("Code") String ticker,
            @JsonProperty("Exchange") String exchange,
            @JsonProperty("Name") String name,
            @JsonProperty("Currency") String currency,
            @JsonProperty("Type") String type) {

        ImportableListing toListing() {
            if (!ETF.equalsIgnoreCase(type) || ticker == null || exchange == null
                    || name == null || name.isBlank() || currency == null) {
                return null;
            }

            var normalizedTicker = ticker.toUpperCase(Locale.ROOT);
            var exchangeCode = exchange.toUpperCase(Locale.ROOT);
            if (!CODE.matcher(normalizedTicker).matches() || !CODE.matcher(exchangeCode).matches()) {
                return null;
            }

            try {
                var exchangeName = exchangeCode.equals("XETRA") ? "Xetra" : exchangeCode;
                return new ImportableListing(normalizedTicker + "." + exchangeCode,
                        normalizedTicker, exchangeName, Currency.getInstance(currency), name.strip());
            } catch (IllegalArgumentException exception) {
                return null;
            }
        }
    }
}
