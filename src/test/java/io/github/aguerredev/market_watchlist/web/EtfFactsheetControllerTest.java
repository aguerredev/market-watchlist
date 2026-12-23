package io.github.aguerredev.market_watchlist.web;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet;
import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet.Distribution;
import io.github.aguerredev.market_watchlist.factsheets.VanguardFactsheetReader;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class EtfFactsheetControllerTest {

    private static final URI SOURCE = URI.create(
            "https://www.vanguard.co.uk/professional/product/etf/equity/9694/IE00BFMXXD54");
    private static final String PATH = "/factsheets";

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private VanguardFactsheetReader reader;

    @Test
    void explainsAnEtfAndSwitchesLanguagesWithoutFetchingAgain() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(context).build();
        var session = new MockHttpSession();
        when(reader.supports(SOURCE.toString())).thenReturn(true);
        when(reader.read(SOURCE.toString())).thenReturn(new EtfFactsheet(
                SOURCE, "Vanguard ETF", "IE00BFMXXD54", Optional.of("S&P 500 Net Total Return"),
                Optional.of(new BigDecimal("0.0007")), Distribution.ACCUMULATING,
                EtfFactsheet.Replication.PHYSICAL, Optional.of("USD"), List.of("EUR", "USD"),
                EtfFactsheet.CurrencyHedge.UNKNOWN, Optional.of(new EtfFactsheet.HoldingsConcentration(
                        5, new BigDecimal("0.357"), LocalDate.of(2026, 11, 30))),
                Optional.of(new EtfFactsheet.CountryAllocation(LocalDate.of(2026, 10, 30),
                        List.of(new EtfFactsheet.CountryWeight("United States", new BigDecimal("0.805")))))));

        mvc.perform(post(PATH).session(session).param("url", SOURCE.toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(PATH));
        mvc.perform(get(PATH).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("IE00BFMXXD54")))
                .andExpect(content().string(containsString("0.07%")))
                .andExpect(content().string(containsString("Accumulating")))
                .andExpect(content().string(containsString("EUR, USD")))
                .andExpect(content().string(containsString("representative sample")))
                .andExpect(content().string(containsString("Not stated")))
                .andExpect(content().string(containsString("Largest positions shown: 5. Combined weight: 35.7%")))
                .andExpect(content().string(containsString("Holdings as of Nov 30, 2026")))
                .andExpect(content().string(containsString("Allocation as of Oct 30, 2026")))
                .andExpect(content().string(containsString("United States")))
                .andExpect(content().string(containsString("80.5%")));
        mvc.perform(get(PATH).session(session).param("lang", "es-ES"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Índice de referencia")))
                .andExpect(content().string(containsString("Acumulación")))
                .andExpect(content().string(containsString("500 grandes empresas de Estados Unidos")))
                .andExpect(content().string(containsString("dividendos reinvertidos")))
                .andExpect(content().string(containsString("Mayores posiciones mostradas: 5. Peso conjunto: 35,7")))
                .andExpect(content().string(containsString("Posiciones al 30 nov 2026")))
                .andExpect(content().string(containsString("Distribución por países")))
                .andExpect(content().string(containsString("Distribución al 30 oct 2026")))
                .andExpect(content().string(containsString("80,5")))
                .andExpect(content().string(containsString("0,07")));

        verify(reader).supports(SOURCE.toString());
        verify(reader).read(SOURCE.toString());
        verifyNoMoreInteractions(reader);
    }
}
