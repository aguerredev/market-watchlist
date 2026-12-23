package io.github.aguerredev.market_watchlist.quotes;

import java.io.IOException;
import java.util.Optional;

public interface ExternalQuoteReader {

    boolean supports(String url);

    Optional<ExternalQuoteHistory> read(String url) throws IOException;
}
