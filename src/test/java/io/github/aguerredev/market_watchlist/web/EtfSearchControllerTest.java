package io.github.aguerredev.market_watchlist.web;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.List;

import io.github.aguerredev.market_watchlist.quotes.eodhd.EodhdEtfSearchClient;
import io.github.aguerredev.market_watchlist.quotes.eodhd.EodhdRequestBudget;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ImportListingCatalog;
import io.github.aguerredev.market_watchlist.quotes.eodhd.ImportableListing;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class EtfSearchControllerTest {

    private static final String QUERY = "MSCI World";
    private static final ImportableListing LISTING = new ImportableListing(
            "EUNL.XETRA", "EUNL", "Xetra", Currency.getInstance("EUR"), "iShares Core MSCI World");
    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-12-12T12:00:00Z"), ZoneOffset.UTC);

    private final EodhdEtfSearchClient client = mock(EodhdEtfSearchClient.class);
    private final ImportListingCatalog catalog = mock(ImportListingCatalog.class);
    private final EtfSearchController controller =
            new EtfSearchController(client, new EodhdRequestBudget(), catalog, CLOCK);

    @Test
    void searchesOnceAndAddsTheSelectedServerSideResult() {
        var session = new MockHttpSession();
        var model = new ExtendedModelMap();
        assertEquals("etf-search", controller.showSearch(null, null, session, model));
        var token = (String) model.get("formToken");
        var redirect = new RedirectAttributesModelMap();
        when(client.search(QUERY)).thenReturn(List.of(LISTING));

        assertEquals("redirect:/etfs/search", controller.search(QUERY, token, null, session, redirect));
        assertEquals("redirect:/etfs/search", controller.search(QUERY, token, null, session, redirect));
        assertEquals("redirect:/", controller.add(LISTING.providerSymbol(), token, null, session, redirect));

        verify(client).search(QUERY);
        verifyNoMoreInteractions(client);
        verify(catalog).registerAndFollow(LISTING);
        assertEquals(LISTING.providerSymbol(), redirect.asMap().get("symbol"));
    }

    @Test
    void rejectsAnUnlistedSymbolAfterSearch() {
        var session = new MockHttpSession();
        var model = new ExtendedModelMap();
        controller.showSearch(null, null, session, model);
        var token = (String) model.get("formToken");
        var redirect = new RedirectAttributesModelMap();
        when(client.search(QUERY)).thenReturn(List.of(LISTING));
        controller.search(QUERY, token, null, session, redirect);

        var exception = assertThrows(ResponseStatusException.class,
                () -> controller.add("UNKNOWN.XETRA", token, null, session, redirect));

        assertEquals(404, exception.getStatusCode().value());
        verifyNoInteractions(catalog);
    }
}

