package io.github.aguerredev.market_watchlist.quotes.eodhd;

import java.util.Currency;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class EodhdEtfSearchClientTest {

    @Test
    void searchesByEncodedNameAndMapsTheCanonicalListing() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new EodhdEtfSearchClient(builder, "test-token");

        server.expect(requestTo("https://eodhd.com/api/search/MSCI%20World"
                        + "?api_token=test-token&type=etf&limit=15&fmt=json"))
                .andRespond(withSuccess("""
                        [
                            {"Code":"EUNL","Exchange":"XETRA","Name":"iShares Core MSCI World",
                             "Currency":"EUR","Type":"ETF","ISIN":"IE00B4L5Y983"},
                            {"Code":"OTHER","Exchange":"US","Name":"Other","Currency":"USD",
                             "Type":"Common Stock"}
                        ]
                        """, MediaType.APPLICATION_JSON));

        assertEquals(List.of(new ImportableListing("EUNL.XETRA", "EUNL", "Xetra",
                Currency.getInstance("EUR"), "iShares Core MSCI World")),
                client.search("MSCI World"));
        server.verify();
    }
}
