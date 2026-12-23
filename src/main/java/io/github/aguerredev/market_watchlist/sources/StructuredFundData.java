package io.github.aguerredev.market_watchlist.sources;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.jsoup.nodes.Document;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public record StructuredFundData(Optional<String> name, Map<String, String> properties) {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String FUND_TYPE = "InvestmentFund";

    public static Optional<StructuredFundData> from(Document document) {
        for (var script : document.select("script[type=application/ld+json]")) {
            try {
                var root = JSON.readTree(script.data());
                var graph = root == null ? null : root.path("@graph");
                if (graph == null || !graph.isArray()) {
                    continue;
                }
                var fund = findFund(graph);
                if (fund.isPresent()) {
                    return fund.map(node -> readFund(node, graph));
                }
            } catch (JacksonException exception) {
                // Optional structured data can be malformed; the adapter can use HTML.
            }
        }
        return Optional.empty();
    }

    private static Optional<JsonNode> findFund(JsonNode graph) {
        JsonNode fund = null;
        for (var node : graph) {
            var type = node.path("@type");
            if (FUND_TYPE.equals(type.asString(null))
                    || (type.isArray() && type.values().stream().anyMatch(value -> FUND_TYPE.equals(value.asString())))) {
                if (fund != null) {
                    return Optional.empty();
                }
                fund = node;
            }
        }
        return Optional.ofNullable(fund);
    }

    private static StructuredFundData readFund(JsonNode fund, JsonNode graph) {
        var name = Optional.ofNullable(fund.path("name").asString(null)).filter(value -> !value.isBlank());
        var properties = new HashMap<String, String>();
        addProperties(fund, properties);

        var id = fund.path("@id").asString();
        if (!id.isBlank()) {
            for (var node : graph) {
                if (id.equals(node.path("about").path("@id").asString())) {
                    addProperties(node, properties);
                }
            }
        }
        return new StructuredFundData(name, Map.copyOf(properties));
    }

    private static void addProperties(JsonNode node, Map<String, String> properties) {
        for (var property : node.path("additionalProperty")) {
            var key = property.path("name").asString();
            var value = property.path("value").asString();
            if (!key.isBlank() && !value.isBlank()) {
                properties.putIfAbsent(key, value);
            }
        }
    }

    public Optional<String> value(String key) {
        return Optional.ofNullable(properties.get(key));
    }
}
