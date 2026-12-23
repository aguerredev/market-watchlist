package io.github.aguerredev.market_watchlist.factsheets;

import java.io.IOException;

public interface EtfFactsheetReader {

    boolean supports(String url);

    EtfFactsheet read(String url) throws IOException;
}
