package io.github.aguerredev.market_watchlist.quotes.eodhd;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.github.aguerredev.market_watchlist.quotes.ClosingPrice;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

public final class EodhdClosingPriceClient {

    private static final String BASE_URL = "https://eodhd.com";
    private static final String END_OF_DAY_PATH = "/api/eod/{symbol}";
    private static final String DAILY_PERIOD = "d";
    private static final String ASCENDING_ORDER = "a";
    private static final String JSON_FORMAT = "json";

    private static final ParameterizedTypeReference<List<EodhdClosingPrice>> RESPONSE_TYPE =
            new ParameterizedTypeReference<>() {
            };

    private final RestClient restClient;
    private final String apiToken;

    public EodhdClosingPriceClient(RestClient.Builder builder, String apiToken) {
        this.restClient = builder.baseUrl(BASE_URL).build();
        this.apiToken = apiToken;
    }

    public List<ClosingPrice> fetch(String providerSymbol, LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new IllegalArgumentException("The start date must be on or before the end date");
        }

        List<EodhdClosingPrice> response;
        try {
            response = restClient.get()
                    .uri(uri -> uri.path(END_OF_DAY_PATH)
                            .queryParam("api_token", "{token}")
                            .queryParam("from", from)
                            .queryParam("to", to)
                            .queryParam("period", DAILY_PERIOD)
                            .queryParam("order", ASCENDING_ORDER)
                            .queryParam("fmt", JSON_FORMAT)
                            .build(providerSymbol, apiToken))
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(RESPONSE_TYPE);
        } catch (RestClientResponseException exception) {
            throw new IllegalStateException(
                    "EODHD returned HTTP " + exception.getStatusCode().value());
        } catch (RestClientException exception) {
            throw new IllegalStateException("Could not read the EODHD closing price response");
        }

        if (response == null) {
            throw new IllegalStateException("EODHD returned an empty response body");
        }

        return response.stream()
                .map(EodhdClosingPrice::toClosingPrice)
                .sorted(Comparator.comparing(ClosingPrice::date))
                .toList();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record EodhdClosingPrice(LocalDate date, BigDecimal close) {

        ClosingPrice toClosingPrice() {
            if (date == null || close == null || close.signum() <= 0) {
                throw new IllegalStateException("EODHD returned an invalid closing price");
            }

            return new ClosingPrice(date, close);
        }
    }
}