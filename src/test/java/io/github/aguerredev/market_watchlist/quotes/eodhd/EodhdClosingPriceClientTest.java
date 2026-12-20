package io.github.aguerredev.market_watchlist.quotes.eodhd;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import io.github.aguerredev.market_watchlist.quotes.ClosingPrice;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseActions;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class EodhdClosingPriceClientTest {

    private static final String SYMBOL = "VUAA.XETRA";
    private static final String TEST_TOKEN = "test-token";
    private static final LocalDate FROM = LocalDate.of(2026, 12, 10);
    private static final LocalDate TO = LocalDate.of(2026, 12, 11);

    private MockRestServiceServer server;
    private EodhdClosingPriceClient client;

    @BeforeEach
    void setUp() {
        var builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new EodhdClosingPriceClient(builder, TEST_TOKEN);
    }

    @Test
    void returnsUnadjustedClosesInChronologicalOrder() {
        expectHistoryRequest().andRespond(withSuccess("""
                [
                    {"date":"2026-12-11","close":102.50,"adjusted_close":101.25},
                    {"date":"2026-12-10","close":100.00,"adjusted_close":98.75}
                ]
                """, MediaType.APPLICATION_JSON));

        var prices = client.fetch(SYMBOL, FROM, TO);

        assertEquals(List.of(
                new ClosingPrice(FROM, new BigDecimal("100.00")),
                new ClosingPrice(TO, new BigDecimal("102.50"))), prices);
        server.verify();
    }

    @Test
    void returnsAnEmptyListWhenTheRangeHasNoClosings() {
        expectHistoryRequest().andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertEquals(List.of(), client.fetch(SYMBOL, FROM, TO));
        server.verify();
    }

    @Test
    void reportsTheHttpStatusWithoutIncludingTheToken() {
        expectHistoryRequest().andRespond(withStatus(HttpStatus.FORBIDDEN));

        var exception = assertThrows(IllegalStateException.class,
                () -> client.fetch(SYMBOL, FROM, TO));

        assertEquals("EODHD returned HTTP 403", exception.getMessage());
        server.verify();
    }

    private ResponseActions expectHistoryRequest() {
        return server.expect(requestTo(
                        "https://eodhd.com/api/eod/" + SYMBOL
                                + "?api_token=" + TEST_TOKEN
                                + "&from=" + FROM + "&to=" + TO
                                + "&period=d&order=a&fmt=json"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(queryParam("api_token", TEST_TOKEN));
    }
}