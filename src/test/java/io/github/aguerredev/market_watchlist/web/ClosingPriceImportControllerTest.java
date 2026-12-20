package io.github.aguerredev.market_watchlist.web;

import java.util.Currency;
import java.util.Locale;
import java.util.Optional;

import io.github.aguerredev.market_watchlist.quotes.eodhd.ClosingPriceImportService;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ImportListingCatalog;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ImportableListing;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ClosingPriceImportControllerTest {

    private static final ImportableListing LISTING = new ImportableListing(
            "EUNL.XETRA", "EUNL", "Xetra", Currency.getInstance("EUR"), "iShares Core MSCI World");
    private static final String IMPORT_PATH = "/imports";

    private final ImportListingCatalog catalog = mock(ImportListingCatalog.class);
    private final ClosingPriceImportService service = mock(ClosingPriceImportService.class);
    private final ClosingPriceImportForm form = new ClosingPriceImportForm();
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new ClosingPriceImportController(catalog, service))
            .setControllerAdvice(form)
            .build();

    @Test
    void refreshFromTheQuoteRedirectsBackToTheSameQuote() throws Exception {
        var session = new MockHttpSession();
        var token = form.formToken(session);
        when(catalog.find(LISTING.providerSymbol())).thenReturn(Optional.of(LISTING));
        when(service.importPrices(LISTING)).thenReturn(ClosingPriceImportService.Result.IMPORTED);

        mvc.perform(post(IMPORT_PATH).session(session).locale(Locale.US)
                        .param("symbol", LISTING.providerSymbol())
                        .param("formToken", token)
                        .param("returnToWatchlist", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/?symbol=" + LISTING.providerSymbol()))
                .andExpect(flash().attribute("importStatus", "imported"));

        verify(service).importPrices(LISTING);
    }

    @Test
    void rejectsARefreshWithoutTheSessionFormToken() throws Exception {
        mvc.perform(post(IMPORT_PATH)
                        .param("symbol", LISTING.providerSymbol())
                        .param("formToken", "invalid"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(service, catalog);
    }
}

