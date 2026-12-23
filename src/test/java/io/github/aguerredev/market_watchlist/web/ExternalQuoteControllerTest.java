package io.github.aguerredev.market_watchlist.web;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.Currency;
import java.util.List;
import java.util.Optional;

import io.github.aguerredev.market_watchlist.quotes.ClosingPrice;
import io.github.aguerredev.market_watchlist.quotes.ExternalQuoteHistory;
import io.github.aguerredev.market_watchlist.vanguard.VanguardQuoteReader;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class ExternalQuoteControllerTest {

    private static final URI SOURCE = URI.create(
            "https://www.vanguard.co.uk/professional/product/etf/equity/9694/IE00BFMXXD54");

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private VanguardQuoteReader reader;

    @Test
    void chartsPublishedClosesAndExplainsInsufficientWeeksInBothLanguages() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(context).build();
        var session = new MockHttpSession();
        when(reader.supports(SOURCE.toString())).thenReturn(true);
        when(reader.read(SOURCE.toString())).thenReturn(Optional.of(new ExternalQuoteHistory(
                SOURCE, "Sample ETF", Currency.getInstance("GBP"), List.of(
                        new ClosingPrice(LocalDate.of(2020, 1, 2), new BigDecimal("110.00")),
                        new ClosingPrice(LocalDate.of(2020, 1, 3), new BigDecimal("111.28"))), false)));

        mvc.perform(post(ExternalQuoteController.PATH).session(session).param("url", SOURCE.toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(ExternalQuoteController.PATH));
        mvc.perform(get(ExternalQuoteController.PATH).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("price-history-chart")))
                .andExpect(content().string(containsString("Published closes: 2. Trading currency: GBP.")))
                .andExpect(content().string(containsString("Available consecutive weeks: 1. Required for this average: 40.")))
                .andExpect(content().string(containsString("52-week closing range")))
                .andExpect(content().string(containsString("Closes from Jan 2, 2020 to Jan 3, 2020.")))
                .andExpect(content().string(containsString("The available price history covers less than 52 weeks.")))
                .andExpect(content().string(containsString("The latest close is 100.00% of the way")));
        mvc.perform(get(ExternalQuoteController.PATH).session(session).param("lang", "es-ES"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Cierres publicados: 2. Divisa de cotización: GBP.")))
                .andExpect(content().string(containsString("Rango de cierres de 52 semanas")))
                .andExpect(content().string(containsString("La rentabilidad de pasar de 100 a 140")));

        verify(reader).read(SOURCE.toString());
    }
}
