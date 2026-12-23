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
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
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
                .andExpect(content().string(containsString("Not enough price history for this period.")))
                .andExpect(content().string(containsString("Closes from Jan 2, 2020 to Jan 3, 2020.")))
                .andExpect(content().string(containsString("The available price history covers less than 52 weeks.")))
                .andExpect(content().string(containsString("The latest close is 100.00% of the way")));
        mvc.perform(get(ExternalQuoteController.PATH).session(session).param("lang", "es-ES"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Cierres publicados: 2. Divisa de cotización: GBP.")))
                .andExpect(content().string(containsString("Rango de cierres de 52 semanas")))
                .andExpect(content().string(containsString("El historial de precios no alcanza para este período.")))
                .andExpect(content().string(containsString("La rentabilidad de pasar de 100 a 140")));

        verify(reader).read(SOURCE.toString());
    }

    @Test
    void displaysReturnsAndDrawdownsUsingTheSameStartForEachPeriod() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(context).build();
        var session = new MockHttpSession();
        when(reader.supports(SOURCE.toString())).thenReturn(true);
        when(reader.read(SOURCE.toString())).thenReturn(Optional.of(new ExternalQuoteHistory(
                SOURCE, "Sample ETF", Currency.getInstance("GBP"), List.of(
                        new ClosingPrice(LocalDate.of(2023, 9, 29), new BigDecimal("110.00")),
                        new ClosingPrice(LocalDate.of(2024, 6, 28), new BigDecimal("125.00")),
                        new ClosingPrice(LocalDate.of(2024, 7, 1), new BigDecimal("95.00")),
                        new ClosingPrice(LocalDate.of(2024, 8, 30), new BigDecimal("100.00")),
                        new ClosingPrice(LocalDate.of(2024, 9, 30), new BigDecimal("110.00"))), true)));

        mvc.perform(post(ExternalQuoteController.PATH).session(session).param("url", SOURCE.toString()))
                .andExpect(redirectedUrl(ExternalQuoteController.PATH));
        var page = mvc.perform(get(ExternalQuoteController.PATH).session(session))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var document = Jsoup.parse(page);
        assertEquals(List.of("quote-name", "price-history-title", "period-returns-title",
                        "weekly-averages-title", "closing-range-title", "quote-analysis-title"),
                document.select("main h1, main h2, main h3").eachAttr("id"));
        assertEquals("#quote-url-form", document.selectFirst("header.quote-analysis-summary a[href^=#]").attr("href"));
        var rows = document.select("section[aria-labelledby=period-returns-title] dl > div");
        var ranges = document.select("#chart-ranges button");

        assertEquals(List.of("3", "1", "0"), ranges.eachAttr("data-start"));
        assertEquals("", ranges.get(0).attr("data-drawdown-peak"));
        assertEquals("", ranges.get(0).attr("data-drawdown-trough"));
        assertEquals("1", ranges.get(1).attr("data-drawdown-peak"));
        assertEquals("2", ranges.get(1).attr("data-drawdown-trough"));
        assertEquals("1", ranges.get(2).attr("data-drawdown-peak"));
        assertEquals("2", ranges.get(2).attr("data-drawdown-trough"));

        assertEquals(List.of(
                "1 month +10.00% From Aug 30, 2024 to Sep 30, 2024. "
                        + "Maximum drawdown: 0.00% No closing price fell below an earlier close in this period.",
                "3 months -12.00% From Jun 28, 2024 to Sep 30, 2024. "
                        + "Maximum drawdown: -24.00% Peak close: Jun 28, 2024. Low close: Jul 1, 2024.",
                "1 year 0.00% From Sep 29, 2023 to Sep 30, 2024. "
                        + "Maximum drawdown: -24.00% Peak close: Jun 28, 2024. Low close: Jul 1, 2024."),
                rows.eachText());
    }
}
