package io.github.aguerredev.market_watchlist.web;

import java.util.UUID;

import jakarta.servlet.http.HttpSession;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice(assignableTypes = {HomeController.class, ClosingPriceImportController.class})
@Profile("postgres & eodhd")
class ClosingPriceImportForm {

    static final String SESSION_TOKEN = "closingPriceImportFormToken";
    static final String FORM_TOKEN = "formToken";

    @ModelAttribute(FORM_TOKEN)
    public String formToken(HttpSession session) {
        if (session.getAttribute(SESSION_TOKEN) instanceof String token) {
            return token;
        }

        var token = UUID.randomUUID().toString();
        session.setAttribute(SESSION_TOKEN, token);
        return token;
    }
}
