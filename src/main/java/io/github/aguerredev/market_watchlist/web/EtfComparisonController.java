package io.github.aguerredev.market_watchlist.web;

import java.io.IOException;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet;
import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheetReader;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class EtfComparisonController {

    static final String PATH = "/etfs/compare";
    private static final String REDIRECT = "redirect:" + PATH;
    private static final String ATTRIBUTE = "etfComparison";
    private static final int MAX_URL_LENGTH = 2_048;
    private static final int CHARGE_DECIMAL_PLACES = 4;
    private final List<EtfFactsheetReader> readers;

    public EtfComparisonController(List<EtfFactsheetReader> readers) {
        this.readers = List.copyOf(readers);
    }

    @GetMapping(PATH)
    public String show(@SessionAttribute(name = ATTRIBUTE, required = false) Comparison comparison,
            Model model, Locale locale) {
        if (comparison != null) {
            var format = NumberFormat.getPercentInstance(locale);
            format.setMaximumFractionDigits(CHARGE_DECIMAL_PLACES);
            model.addAttribute("funds", List.of(FundColumn.of(comparison.left(), format),
                    FundColumn.of(comparison.right(), format)));
        }
        return "etf-comparison";
    }

    @PostMapping(PATH)
    public String compare(@RequestParam String leftUrl, @RequestParam String rightUrl,
            HttpSession session, RedirectAttributes redirect) {
        session.removeAttribute(ATTRIBUTE);
        var left = readerFor(leftUrl);
        var right = readerFor(rightUrl);

        if (left.isEmpty() || right.isEmpty()) {
            redirect.addFlashAttribute("comparisonError", "comparison.unsupported");
        } else {
            try {
                var leftFund = left.orElseThrow().read(leftUrl);
                var rightFund = leftUrl.strip().equals(rightUrl.strip())
                        ? leftFund : right.orElseThrow().read(rightUrl);
                session.setAttribute(ATTRIBUTE, new Comparison(leftFund, rightFund));
                return REDIRECT;
            } catch (IOException exception) {
                redirect.addFlashAttribute("comparisonError", "comparison.unavailable");
            }
        }

        redirect.addFlashAttribute("leftInput", leftUrl.substring(0, Math.min(MAX_URL_LENGTH, leftUrl.length())));
        redirect.addFlashAttribute("rightInput", rightUrl.substring(0, Math.min(MAX_URL_LENGTH, rightUrl.length())));
        return REDIRECT;
    }

    private Optional<EtfFactsheetReader> readerFor(String url) {
        return url.length() > MAX_URL_LENGTH ? Optional.empty()
                : readers.stream().filter(reader -> reader.supports(url)).findFirst();
    }

    private record Comparison(EtfFactsheet left, EtfFactsheet right) {}

    public record FundColumn(String name, String source, String benchmark, String charge,
            String distributionKey, String replicationKey, String baseCurrency) {
        private static FundColumn of(EtfFactsheet fund, NumberFormat format) {
            return new FundColumn(fund.name(), fund.source().toString(), fund.benchmark().orElse(null),
                    fund.ongoingCharge().map(format::format).orElse(null),
                    "factsheet.distribution-" + fund.distribution().name().toLowerCase(Locale.ROOT),
                    "factsheet.replication-" + fund.replication().name().toLowerCase(Locale.ROOT),
                    fund.baseCurrency().orElse(null));
        }
    }
}
