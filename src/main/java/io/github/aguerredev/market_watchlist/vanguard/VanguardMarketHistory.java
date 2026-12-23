package io.github.aguerredev.market_watchlist.vanguard;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import javax.net.ssl.HttpsURLConnection;

import io.github.aguerredev.market_watchlist.quotes.ClosingPrice;
import io.github.aguerredev.market_watchlist.quotes.ExternalQuoteHistory;
import io.github.aguerredev.market_watchlist.sources.ProductPageHttp;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

final class VanguardMarketHistory {

    private static final String OPERATION = "HistoricalPricesQuery";
    private static final String QUERY = """
            query HistoricalPricesQuery($portIds: [String!]!) {
              funds(portIds: $portIds) {
                portId
                pricingDetails {
                  marketPrices(limit: -1) {
                    items {
                      portId
                      items { price currencyCode asOfDate }
                    }
                  }
                }
              }
            }
            """;
    private static final int MIN_MATCHING_CLOSES = 2;
    private static final int MAX_RESPONSE_BYTES = 4_000_000;
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .build();

    private VanguardMarketHistory() {}

    static ExternalQuoteHistory extend(ExternalQuoteHistory tableHistory) {
        if (tableHistory.closes().size() < MIN_MATCHING_CLOSES) {
            return tableHistory;
        }

        var request = VanguardProductPage.marketHistoryRequest(tableHistory.source());
        try {
            return match(fetch(request), request.fundId(), tableHistory).orElse(tableHistory);
        } catch (IOException | JacksonException exception) {
            return tableHistory;
        }
    }

    private static JsonNode fetch(VanguardProductPage.MarketHistoryRequest request) throws IOException {
        var body = JSON.writeValueAsBytes(Map.of(
                "operationName", OPERATION, "query", QUERY, "variables", Map.of("portIds", List.of(request.fundId()))));
        var connection = ProductPageHttp.openConnection(request.endpoint());
        try {
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("X-Consumer-ID", request.consumerId());
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(body.length);
            try (var stream = connection.getOutputStream()) {
                stream.write(body);
            }

            var responseCode = connection.getResponseCode();
            if (responseCode != HttpsURLConnection.HTTP_OK) {
                throw new IOException("Vanguard market history request failed: " + responseCode);
            }

            try (var stream = connection.getInputStream()) {
                var response = stream.readNBytes(MAX_RESPONSE_BYTES + 1);
                if (response.length > MAX_RESPONSE_BYTES) {
                    throw new IOException("The Vanguard market history exceeds the size limit");
                }
                return JSON.readTree(response);
            }
        } finally {
            connection.disconnect();
        }
    }

    static Optional<ExternalQuoteHistory> match(JsonNode response, String fundId, ExternalQuoteHistory tableHistory) {
        if (response == null) {
            return Optional.empty();
        }
        var funds = response.path("data").path("funds");
        if (!response.path("errors").isEmpty() || !funds.isArray() || funds.size() != 1
                || !fundId.equals(funds.get(0).path("portId").asString())) {
            return Optional.empty();
        }

        var groups = funds.get(0).path("pricingDetails").path("marketPrices").path("items");
        if (!groups.isArray()) {
            return Optional.empty();
        }

        var matches = new ArrayList<TreeMap<LocalDate, ClosingPrice>>();
        for (var group : groups) {
            var prices = readSeries(group.path("items"), tableHistory.currency().getCurrencyCode());
            if (!prices.isEmpty() && tableHistory.closes().stream().allMatch(close -> {
                var candidate = prices.get(close.date());
                return candidate != null && candidate.price().compareTo(close.price()) == 0;
            })) {
                matches.add(prices);
            }
        }

        if (matches.size() != 1 || matches.getFirst().size() <= tableHistory.closes().size()) {
            return Optional.empty();
        }
        return Optional.of(new ExternalQuoteHistory(tableHistory.source(), tableHistory.name(), tableHistory.currency(),
                List.copyOf(matches.getFirst().values()), true));
    }

    private static TreeMap<LocalDate, ClosingPrice> readSeries(JsonNode rows, String currency) {
        var prices = new TreeMap<LocalDate, ClosingPrice>();
        if (!rows.isArray()) {
            return prices;
        }

        try {
            for (var row : rows) {
                var priceNode = row.path("price");
                if (!currency.equals(row.path("currencyCode").asString()) || !priceNode.isNumber()
                        || priceNode.decimalValue().signum() <= 0) {
                    prices.clear();
                    break;
                }

                var date = LocalDate.parse(row.path("asOfDate").asString());
                var price = priceNode.decimalValue();
                var existing = prices.putIfAbsent(date, new ClosingPrice(date, price));
                if (existing != null && existing.price().compareTo(price) != 0) {
                    prices.clear();
                    break;
                }
            }
        } catch (DateTimeParseException exception) {
            prices.clear();
        }
        return prices;
    }
}
