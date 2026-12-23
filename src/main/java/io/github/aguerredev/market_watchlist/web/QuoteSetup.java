package io.github.aguerredev.market_watchlist.web;

import java.util.UUID;

import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

record QuoteSetup(String token, EtfFactsheet factsheet) {

    private static final String SESSION_ATTRIBUTE = "quoteAnalysisSetup";

    static QuoteSetup start(HttpSession session, EtfFactsheet factsheet) {
        if (session.getAttribute(SESSION_ATTRIBUTE) instanceof QuoteSetup existing
                && existing.factsheet().source().equals(factsheet.source())) {
            return existing;
        }
        var setup = new QuoteSetup(UUID.randomUUID().toString(), factsheet);
        session.setAttribute(SESSION_ATTRIBUTE, setup);
        return setup;
    }

    static QuoteSetup require(HttpSession session, String token) {
        if (session.getAttribute(SESSION_ATTRIBUTE) instanceof QuoteSetup setup && setup.token().equals(token)) {
            return setup;
        }
        throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
