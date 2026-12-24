package io.github.aguerredev.market_watchlist.web;

import java.io.IOException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet;
import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheetReader;
import io.github.aguerredev.market_watchlist.quotes.ExternalQuoteHistory;
import io.github.aguerredev.market_watchlist.quotes.ExternalQuoteReader;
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
    private static final int COST_COMPARISON_INVESTMENT = 1_000;
    private final List<EtfFactsheetReader> readers;

    private final List<ExternalQuoteReader> quoteReaders;
    private final SavedEtfQuotes savedQuotes;

    public EtfComparisonController(List<EtfFactsheetReader> readers, List<ExternalQuoteReader> quoteReaders,
            SavedEtfQuotes savedQuotes) {
        this.readers = List.copyOf(readers);
        this.quoteReaders = List.copyOf(quoteReaders);
        this.savedQuotes = savedQuotes;
    }

    @GetMapping(path = PATH, params = {"leftUrl", "rightUrl"})
    public String openSharedComparison(@RequestParam String leftUrl, @RequestParam String rightUrl,
            @RequestParam(required = false) String leftListing, @RequestParam(required = false) String rightListing,
            HttpSession session, RedirectAttributes redirect) {
        return loadComparison(leftUrl, rightUrl, leftListing, rightListing, session, redirect);
    }

    @GetMapping(PATH)
    public String show(@SessionAttribute(name = ATTRIBUTE, required = false) Comparison comparison,
            @RequestParam(required = false) String leftUrl, Model model, Locale locale) {
        if (leftUrl != null && readerFor(leftUrl).isPresent()) {
            model.addAttribute("leftInput", leftUrl.strip());
            model.addAttribute("comparisonPrefill", leftUrl.strip());
            return "etf-comparison";
        }
        if (comparison != null) {
            var format = NumberFormat.getPercentInstance(locale);
            format.setMaximumFractionDigits(CHARGE_DECIMAL_PLACES);
            model.addAttribute("funds", List.of(FundColumn.of(comparison.left(), format),
                    FundColumn.of(comparison.right(), format)));
            model.addAttribute("ongoingCostDifference", ongoingCostDifference(comparison, locale));
            var holdings = HoldingsComparison.of(
                    comparison.left().holdings().orElse(null), comparison.right().holdings().orElse(null), locale);
            model.addAttribute("holdingsComparison", holdings);
            model.addAttribute("allocation", EtfAllocationView.of(comparison.leftAllocationPercent(),
                    comparison.left().ongoingCharge(), comparison.right().ongoingCharge(), holdings, locale));
            var leftShare = EtfAllocationView.share(comparison.leftAllocationPercent());
            var leftAllocation = comparison.left().countryAllocation().orElse(null);
            var rightAllocation = comparison.right().countryAllocation().orElse(null);
            var geographyDates = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale);
            model.addAttribute("geographicRows", AllocationComparison.countries(leftAllocation, rightAllocation, leftShare, locale));
            model.addAttribute("leftAllocationDate", leftAllocation == null ? null : geographyDates.format(leftAllocation.asOf()));
            model.addAttribute("rightAllocationDate", rightAllocation == null ? null : geographyDates.format(rightAllocation.asOf()));
            var leftSectors = comparison.left().sectorAllocation().orElse(null);
            var rightSectors = comparison.right().sectorAllocation().orElse(null);
            model.addAttribute("sectorRows", AllocationComparison.sectors(leftSectors, rightSectors, leftShare, locale));
            model.addAttribute("leftSectorConcentration", AllocationComparison.sectorConcentration(leftSectors, locale));
            model.addAttribute("rightSectorConcentration", AllocationComparison.sectorConcentration(rightSectors, locale));
            model.addAttribute("leftSectorDate", leftSectors == null ? null : geographyDates.format(leftSectors.asOf()));
            model.addAttribute("rightSectorDate", rightSectors == null ? null : geographyDates.format(rightSectors.asOf()));
            model.addAttribute("leftSeries", comparison.leftSeries());
            model.addAttribute("rightSeries", comparison.rightSeries());
            model.addAttribute("leftSelection", comparison.leftSelection());
            model.addAttribute("rightSelection", comparison.rightSelection());
            model.addAttribute("sharedLeftListing", selectedSymbol(comparison.leftSeries(), comparison.leftSelection()));
            model.addAttribute("sharedRightListing", selectedSymbol(comparison.rightSeries(), comparison.rightSelection()));
            var returns = comparison.returns();
            model.addAttribute("returnsUnavailable", returns.unavailableKey());
            if (returns.endDate() != null) {
                var dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale);
                var returnFormat = PriceHistoryView.percentFormat(locale);
                model.addAttribute("returnCurrency", returns.currency());
                model.addAttribute("returnEndDate", dateFormat.format(returns.endDate()));
                var dates = returns.closes().stream().map(EtfReturnComparison.SharedClose::date).toList();
                var ranges = returns.periods().stream().filter(period -> period.startDate() != null)
                        .map(period -> new ChartPeriod(period.key(), dates.indexOf(period.startDate()),
                                period.blendedIndex()))
                        .toList();
                if (!ranges.isEmpty()) {
                    model.addAttribute("comparisonChartRanges", ranges);
                    model.addAttribute("comparisonChartBlended", ranges.stream().map(ChartPeriod::blendedIndex).toList());
                    model.addAttribute("comparisonChartDates", dates.stream().map(dateFormat::format).toList());
                    model.addAttribute("comparisonChartLeft", returns.closes().stream()
                            .map(EtfReturnComparison.SharedClose::left).toList());
                    model.addAttribute("comparisonChartRight", returns.closes().stream()
                            .map(EtfReturnComparison.SharedClose::right).toList());
                }
                model.addAttribute("returnRows", returns.periods().stream().map(period ->
                        period.startDate() == null ? new ReturnRow(period.key(), null, List.of(), false)
                                : new ReturnRow(period.key(), dateFormat.format(period.startDate()),
                                        List.of(PerformanceCell.of(period.left(), returnFormat, dateFormat),
                                                PerformanceCell.of(period.right(), returnFormat, dateFormat),
                                                PerformanceCell.of(period.blended(), returnFormat, dateFormat)), true))
                        .toList());
            }
        }
        return "etf-comparison";
    }

    @PostMapping(PATH)
    public String compare(@RequestParam String leftUrl, @RequestParam String rightUrl,
            HttpSession session, RedirectAttributes redirect) {
        return loadComparison(leftUrl, rightUrl, null, null, session, redirect);
    }

    private String loadComparison(String leftUrl, String rightUrl, String leftListing, String rightListing,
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
                var leftSeries = histories(leftFund);
                var rightSeries = leftFund == rightFund ? leftSeries : histories(rightFund);
                var requestedLeft = listingIndex(leftSeries, leftListing);
                var requestedRight = listingIndex(rightSeries, rightListing);
                int leftSelection = requestedLeft.orElse(0);
                int rightSelection = requestedRight.orElseGet(
                        () -> matchingCurrencyIndex(leftSeries, leftSelection, rightSeries));
                if ((leftListing != null && !leftListing.isBlank() && requestedLeft.isEmpty())
                        || (rightListing != null && !rightListing.isBlank() && requestedRight.isEmpty())) {
                    redirect.addFlashAttribute("sharedListingUnavailable", true);
                }
                session.setAttribute(ATTRIBUTE, new Comparison(leftFund, rightFund, leftSeries, rightSeries,
                        leftSelection, rightSelection, EtfAllocationView.DEFAULT_LEFT_PERCENT));
                return REDIRECT;
            } catch (IOException exception) {
                redirect.addFlashAttribute("comparisonError", "comparison.unavailable");
            }
        }

        redirect.addFlashAttribute("leftInput", leftUrl.substring(0, Math.min(MAX_URL_LENGTH, leftUrl.length())));
        redirect.addFlashAttribute("rightInput", rightUrl.substring(0, Math.min(MAX_URL_LENGTH, rightUrl.length())));
        return REDIRECT;
    }

    private static OngoingCostDifference ongoingCostDifference(Comparison comparison, Locale locale) {
        var leftCharge = comparison.left().ongoingCharge();
        var rightCharge = comparison.right().ongoingCharge();
        if (leftCharge.isEmpty() || rightCharge.isEmpty()) {
            return null;
        }
        var rateDifference = leftCharge.orElseThrow().subtract(rightCharge.orElseThrow());
        var amount = rateDifference.abs().multiply(BigDecimal.valueOf(COST_COMPARISON_INVESTMENT));
        var format = NumberFormat.getNumberInstance(locale);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(CHARGE_DECIMAL_PLACES);
        var lowerCostFund = switch (rateDifference.signum()) {
            case -1 -> comparison.left().name();
            case 1 -> comparison.right().name();
            default -> null;
        };
        return new OngoingCostDifference(lowerCostFund, format.format(amount),
                NumberFormat.getIntegerInstance(locale).format(COST_COMPARISON_INVESTMENT));
    }

    public record OngoingCostDifference(String lowerCostFund, String amount, String investment) {}

    private Optional<EtfFactsheetReader> readerFor(String url) {
        return url.length() > MAX_URL_LENGTH ? Optional.empty()
                : readers.stream().filter(reader -> reader.supports(url)).findFirst();
    }

    @PostMapping(PATH + "/listings")
    public String selectListings(@RequestParam int left, @RequestParam int right,
            @SessionAttribute(name = ATTRIBUTE, required = false) Comparison current,
            HttpSession session) {
        if (current != null && left >= 0 && left < current.leftSeries().size()
                && right >= 0 && right < current.rightSeries().size()) {
            session.setAttribute(ATTRIBUTE, new Comparison(current.left(), current.right(),
                    current.leftSeries(), current.rightSeries(), left, right, current.leftAllocationPercent()));
        }
        return REDIRECT;
    }

    @PostMapping(PATH + "/allocation")
    public String updateAllocation(@RequestParam int leftPercent,
            @SessionAttribute(name = ATTRIBUTE, required = false) Comparison current,
            HttpSession session, RedirectAttributes redirect) {
        if (current != null) {
            if (leftPercent < 0 || leftPercent > EtfAllocationView.MAX_PERCENT) {
                redirect.addFlashAttribute("allocationInvalid", true);
            } else {
                session.setAttribute(ATTRIBUTE, new Comparison(current.left(), current.right(),
                        current.leftSeries(), current.rightSeries(), current.leftSelection(),
                        current.rightSelection(), leftPercent));
            }
        }
        return REDIRECT + "#comparison-allocation";
    }

    private List<Series> histories(EtfFactsheet fund) {
        var reader = quoteReaders.stream().filter(candidate -> candidate.supports(fund.source().toString())).findFirst();
        if (reader.isPresent()) {
            try {
                return reader.orElseThrow().read(fund.source().toString())
                        .map(history -> List.of(new Series(null, history))).orElseGet(List::of);
            } catch (IOException exception) {
                return List.of();
            }
        }

        return savedQuotes.listingsWithHistory(fund, null).stream()
                .flatMap(listing -> savedQuotes.history(fund, listing)
                        .map(history -> new Series(listing.providerSymbol(), history)).stream())
                .toList();
    }

    private static String selectedSymbol(List<Series> series, int selection) {
        return series.isEmpty() ? null : series.get(selection).symbol();
    }

    private static OptionalInt listingIndex(List<Series> series, String symbol) {
        if (symbol != null && !symbol.isBlank()) {
            for (int index = 0; index < series.size(); index++) {
                if (symbol.equals(series.get(index).symbol())) {
                    return OptionalInt.of(index);
                }
            }
        }
        return OptionalInt.empty();
    }

    private static int matchingCurrencyIndex(List<Series> left, int leftSelection, List<Series> right) {
        if (!left.isEmpty()) {
            for (int index = 0; index < right.size(); index++) {
                if (right.get(index).history().currency().equals(left.get(leftSelection).history().currency())) {
                    return index;
                }
            }
        }
        return 0;
    }

    public record Series(String symbol, ExternalQuoteHistory history) {}

    private record Comparison(EtfFactsheet left, EtfFactsheet right, List<Series> leftSeries,
            List<Series> rightSeries, int leftSelection, int rightSelection, int leftAllocationPercent) {
        EtfReturnComparison returns() {
            return EtfReturnComparison.calculate(
                    leftSeries.isEmpty() ? null : leftSeries.get(leftSelection).history(),
                    rightSeries.isEmpty() ? null : rightSeries.get(rightSelection).history(),
                    EtfAllocationView.share(leftAllocationPercent));
        }
    }

    public record ChartPeriod(String key, int startIndex, List<BigDecimal> blendedIndex) {}

    public record ReturnRow(String key, String startDate, List<PerformanceCell> cells, boolean available) {}

    public record PerformanceCell(String priceReturn, String drawdown, String peakDate, String troughDate) {
        private static PerformanceCell of(EtfReturnComparison.Performance performance,
                NumberFormat format, DateTimeFormatter dates) {
            var priceReturn = PriceHistoryView.formatSignedPercent(performance.priceReturn(), format);
            return performance.drawdown()
                    .map(fall -> new PerformanceCell(priceReturn, format.format(fall.change()),
                            dates.format(fall.peak().date()), dates.format(fall.trough().date())))
                    .orElseGet(() -> new PerformanceCell(priceReturn, format.format(BigDecimal.ZERO), null, null));
        }
    }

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
