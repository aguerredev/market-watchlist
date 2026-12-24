package io.github.aguerredev.market_watchlist.web;

import java.io.IOException;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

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
public class EtfFactsheetController {

    static final String PATH = "/factsheets";
    private static final String VIEW = "etf-factsheet";
    private static final String REDIRECT = "redirect:" + PATH;
    private static final int PORTFOLIO_WEIGHT_DECIMAL_PLACES = 2;
    private static final int DISPLAYED_ALLOCATION_WEIGHTS = 5;
    static final String FACTSHEET_ATTRIBUTE = "explainedEtfFactsheet";

    private final List<EtfFactsheetReader> readers;
    public EtfFactsheetController(List<EtfFactsheetReader> readers) {
        this.readers = List.copyOf(readers);
    }

    @GetMapping(PATH)
    public String show(
            @SessionAttribute(name = FACTSHEET_ATTRIBUTE, required = false) EtfFactsheet factsheet,
            Model model, Locale locale) {
        if (factsheet != null) {
            var chargeFormat = NumberFormat.getPercentInstance(locale);
            chargeFormat.setMaximumFractionDigits(4);

            model.addAttribute("factsheet", factsheet);
            model.addAttribute("benchmark", factsheet.benchmark().orElse(null));
            model.addAttribute("charge", factsheet.ongoingCharge().map(chargeFormat::format).orElse(null));
            model.addAttribute("distribution", factsheet.distribution().name().toLowerCase(Locale.ROOT));
            model.addAttribute("replication", factsheet.replication().name().toLowerCase(Locale.ROOT));
            model.addAttribute("hedge", factsheet.currencyHedge().name().toLowerCase(Locale.ROOT));
            var weightFormat = NumberFormat.getPercentInstance(locale);
            weightFormat.setMaximumFractionDigits(PORTFOLIO_WEIGHT_DECIMAL_PLACES);
            var dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale);

            factsheet.holdingsConcentration().ifPresent(concentration -> {
                model.addAttribute("holdingsCount", concentration.positionCount());
                model.addAttribute("holdingsWeight", weightFormat.format(concentration.weight()));
                model.addAttribute("holdingsDate", dateFormat.format(concentration.asOf()));
            });
            factsheet.countryAllocation().ifPresent(allocation -> {
                var countries = allocation.countries().stream()
                        .filter(country -> country.weight().signum() > 0)
                        .sorted(Comparator.comparing(EtfFactsheet.CountryWeight::weight).reversed())
                        .limit(AllocationComparison.DISPLAY_LIMIT)
                        .map(country -> new DisplayWeight(country.country(), weightFormat.format(country.weight())))
                        .toList();
                model.addAttribute("countryWeights", countries);
                model.addAttribute("countryAllocationDate", dateFormat.format(allocation.asOf()));
            });
            factsheet.sectorAllocation().ifPresent(allocation -> {
                var sectors = allocation.sectors().stream()
                        .filter(sector -> sector.weight().signum() > 0)
                        .sorted(Comparator.comparing(EtfFactsheet.SectorWeight::weight).reversed())
                        .limit(DISPLAYED_ALLOCATION_WEIGHTS)
                        .map(sector -> new DisplayWeight(sector.sector(), weightFormat.format(sector.weight())))
                        .toList();
                model.addAttribute("sectorWeights", sectors);
                model.addAttribute("sectorAllocationDate", dateFormat.format(allocation.asOf()));
            });
        }

        return VIEW;
    }

    public record DisplayWeight(String name, String weight) {}

    @PostMapping(PATH)
    public String explain(@RequestParam("url") String url, HttpSession session, RedirectAttributes redirect) {
        session.removeAttribute(FACTSHEET_ATTRIBUTE);

        try {
            var reader = readers.stream()
                    .filter(candidate -> candidate.supports(url))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Unsupported ETF factsheet source"));
            session.setAttribute(FACTSHEET_ATTRIBUTE, reader.read(url));
        } catch (IllegalArgumentException exception) {
            redirect.addFlashAttribute("factsheetError", "factsheet.error-unsupported");
        } catch (IOException exception) {
            redirect.addFlashAttribute("factsheetError", "factsheet.error-unavailable");
        }

        return REDIRECT;
    }
}
