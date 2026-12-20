package io.github.aguerredev.market_watchlist.quotes.eodhd;

import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
@Profile("postgres & eodhd")
class EodhdClientConfig {

    private static final Duration CONNECTION_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(15);

    @Bean
    Clock eodhdClock() {
        return Clock.systemUTC();
    }

    @Bean
    EodhdClosingPriceClient eodhdClosingPriceClient(@Value("${EODHD_API_TOKEN}") String token) {
        return new EodhdClosingPriceClient(clientBuilder(token), token);
    }

    @Bean
    EodhdEtfSearchClient eodhdEtfSearchClient(@Value("${EODHD_API_TOKEN}") String token) {
        return new EodhdEtfSearchClient(clientBuilder(token), token);
    }

    private RestClient.Builder clientBuilder(String token) {
        if (token.isBlank()) {
            throw new IllegalArgumentException("EODHD_API_TOKEN must contain an API token");
        }

        var requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(CONNECTION_TIMEOUT);
        requestFactory.setReadTimeout(READ_TIMEOUT);

        return RestClient.builder().requestFactory(requestFactory);
    }
}
