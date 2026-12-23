package io.github.aguerredev.market_watchlist.web;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Currency;
import java.util.List;
import java.util.Locale;

import io.github.aguerredev.market_watchlist.quotes.ClosingPrice;
import io.github.aguerredev.market_watchlist.quotes.ClosingPriceRange;
import io.github.aguerredev.market_watchlist.quotes.DailyChange;
import io.github.aguerredev.market_watchlist.quotes.MaximumDrawdown;
import io.github.aguerredev.market_watchlist.quotes.MovingAverage;
import io.github.aguerredev.market_watchlist.quotes.MovingAverageTrend;
import io.github.aguerredev.market_watchlist.quotes.WeeklyMovingAverages;
import org.springframework.ui.Model;

public final class PriceHistoryView {

    private static final List<ChartRange> CHART_RANGES = List.of(
            new ChartRange("1m", 1),
            new ChartRange("3m", 3),
            new ChartRange("1y", 12));
    private static final String DEFAULT_CHART_RANGE = "1y";
    private static final int DAILY_CHANGE_MINIMUM_CLOSES = 2;
    private static final int MOVING_AVERAGE_PERIOD = 3;
    private static final int TREND_MINIMUM_CLOSES = MOVING_AVERAGE_PERIOD + 1;
    private static final int PERCENT_FRACTION_DIGITS = 2;
    private static final RoundingMode PRICE_ROUNDING = RoundingMode.HALF_EVEN;

    private PriceHistoryView() {}

    static void addHistory(
            Model model, List<ClosingPrice> history, Currency currency, Locale locale,
            boolean sampleData) {
        var prices = history.stream().map(ClosingPrice::price).toList();
        var latest = history.getLast();
        var priceDigits = currency.getDefaultFractionDigits();
        var displayedClose = latest.price().setScale(priceDigits, PRICE_ROUNDING);

        var priceFormat = NumberFormat.getCurrencyInstance(locale);
        priceFormat.setCurrency(currency);
        priceFormat.setMinimumFractionDigits(priceDigits);
        priceFormat.setMaximumFractionDigits(priceDigits);

        var dateFormat = dateFormat(locale);

        model.addAttribute("latestClose", priceFormat.format(displayedClose));
        model.addAttribute("latestDate", dateFormat.format(latest.date()));
        model.addAttribute("chartLabels", history.stream()
                .map(close -> dateFormat.format(close.date()))
                .toList());
        model.addAttribute("chartPrices", prices);
        model.addAttribute("chartRanges", CHART_RANGES.stream()
                .map(range -> chartRangeView(range, history, latest.date()))
                .toList());

        var percentFormat = percentFormat(locale);

        var range = ClosingPriceRange.fromChronologicalHistory(history);
        model.addAttribute("closingRange", new ClosingRangeView(
                priceFormat.format(range.low()), priceFormat.format(range.high()),
                dateFormat.format(range.firstCloseDate()), dateFormat.format(range.lastCloseDate()),
                range.partialHistory(), range.position().orElse(null),
                range.position().map(percentFormat::format).orElse(null)));

        if (prices.size() >= DAILY_CHANGE_MINIMUM_CLOSES) {
            var previousClose = prices.get(prices.size() - DAILY_CHANGE_MINIMUM_CLOSES);
            var change = DailyChange.calculate(previousClose, latest.price());
            model.addAttribute("dailyChange", formatSignedPercent(change, percentFormat));
            model.addAttribute("dailyChangeDirection", change.signum());
        }

        if (prices.size() >= MOVING_AVERAGE_PERIOD) {
            addMovingAverage(model, prices, displayedClose, priceFormat, priceDigits);
        }

        if (!sampleData) {
            var today = LocalDate.now(ZoneOffset.UTC);
            var readings = WeeklyMovingAverages.calculate(history, today);
            model.addAttribute("chartOverlays", WeeklyMovingAverages.chartOverlays(history, today));
            readings.getFirst().lastCloseDate().ifPresent(date ->
                    model.addAttribute("weeklyThrough", dateFormat.format(date)));
            model.addAttribute("weeklyAverages", readings.stream()
                    .map(reading -> weeklyView(reading, latest.price(), displayedClose,
                            priceFormat, percentFormat, priceDigits))
                    .toList());
        }
    }

    static List<PeriodPerformanceView> periodPerformance(List<ClosingPrice> history, Locale locale) {
        var latest = history.getLast();
        var dateFormat = dateFormat(locale);
        var percentFormat = percentFormat(locale);

        return CHART_RANGES.stream().map(range -> {
            var cutoff = latest.date().minusMonths(range.months());
            var startIndex = history.size() - 1;
            while (startIndex >= 0 && history.get(startIndex).date().isAfter(cutoff)) {
                startIndex--;
            }

            var selected = DEFAULT_CHART_RANGE.equals(range.key());
            if (startIndex < 0) {
                var chartRange = new ChartRangeView(range.key(), 0, selected, null, null);
                return new PeriodPerformanceView(chartRange, null, null, null, null);
            }

            var start = history.get(startIndex);
            var fall = MaximumDrawdown.fromChronologicalHistory(history.subList(startIndex, history.size()))
                    .orElse(null);
            var drawdown = fall == null
                    ? new DrawdownView(percentFormat.format(BigDecimal.ZERO), null, null)
                    : new DrawdownView(percentFormat.format(fall.change()), dateFormat.format(fall.peak().date()),
                            dateFormat.format(fall.trough().date()));
            var chartRange = new ChartRangeView(range.key(), startIndex, selected,
                    fall == null ? null : history.indexOf(fall.peak()),
                    fall == null ? null : history.indexOf(fall.trough()));
            return new PeriodPerformanceView(chartRange,
                    formatSignedPercent(DailyChange.calculate(start.price(), latest.price()), percentFormat),
                    dateFormat.format(start.date()), dateFormat.format(latest.date()), drawdown);
        }).toList();
    }

    private static DateTimeFormatter dateFormat(Locale locale) {
        return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale);
    }

    private static NumberFormat percentFormat(Locale locale) {
        var format = NumberFormat.getPercentInstance(locale);
        format.setMinimumFractionDigits(PERCENT_FRACTION_DIGITS);
        format.setMaximumFractionDigits(PERCENT_FRACTION_DIGITS);
        return format;
    }

    public record PeriodPerformanceView(
            ChartRangeView chartRange, String formattedReturn, String startDate, String endDate,
            DrawdownView drawdown) {}

    public record DrawdownView(String formattedChange, String peakDate, String troughDate) {}

    private static WeeklyAverageView weeklyView(
            WeeklyMovingAverages.Reading reading, BigDecimal latestClose, BigDecimal displayedClose,
            NumberFormat priceFormat, NumberFormat percentFormat, int priceDigits) {
        if (reading.current().isEmpty()) {
            return new WeeklyAverageView(reading.period(), reading.availableWeeks(), null, null, null);
        }

        var average = reading.current().orElseThrow();
        var displayedAverage = average.setScale(priceDigits, PRICE_ROUNDING);
        var distance = DailyChange.calculate(average, latestClose);
        var trendKey = reading.previous()
                .map(previous -> previous.setScale(priceDigits, PRICE_ROUNDING))
                .map(previous -> MovingAverageTrend.assess(displayedClose, displayedAverage, previous))
                .map(trend -> "home.weekly-trend-" + trend.name().toLowerCase(Locale.ROOT))
                .orElse(null);

        return new WeeklyAverageView(reading.period(), reading.availableWeeks(),
                priceFormat.format(displayedAverage), formatSignedPercent(distance, percentFormat),
                trendKey);
    }

    private static String formatSignedPercent(BigDecimal change, NumberFormat format) {
        var prefix = change.signum() > 0 ? "+" : "";
        return prefix + format.format(change);
    }

    private static void addMovingAverage(
            Model model, List<BigDecimal> prices, BigDecimal displayedClose,
            NumberFormat priceFormat, int priceDigits) {
        var currentAverage = MovingAverage.calculate(prices, MOVING_AVERAGE_PERIOD)
                .setScale(priceDigits, PRICE_ROUNDING);

        model.addAttribute("movingAverage", priceFormat.format(currentAverage));
        model.addAttribute("movingAveragePeriod", MOVING_AVERAGE_PERIOD);
        model.addAttribute("movingAverageComparison", displayedClose.compareTo(currentAverage));

        if (prices.size() >= TREND_MINIMUM_CLOSES) {
            var previousPrices = prices.subList(0, prices.size() - 1);
            var previousAverage = MovingAverage.calculate(previousPrices, MOVING_AVERAGE_PERIOD)
                    .setScale(priceDigits, PRICE_ROUNDING);
            var trend = MovingAverageTrend.assess(displayedClose, currentAverage, previousAverage);

            model.addAttribute("previousMovingAverage", priceFormat.format(previousAverage));
            model.addAttribute("movingAverageTrendKey", switch (trend) {
                case BULLISH -> "home.moving-average-trend-bullish";
                case BEARISH -> "home.moving-average-trend-bearish";
                case MIXED -> "home.moving-average-trend-mixed";
                case NEUTRAL -> "home.moving-average-trend-neutral";
            });
        }
    }

    private static ChartRangeView chartRangeView(
            ChartRange range, List<ClosingPrice> history, LocalDate latestDate) {
        var cutoff = latestDate.minusMonths(range.months());
        var startIndex = Math.toIntExact(history.stream()
                .takeWhile(close -> close.date().isBefore(cutoff))
                .count());
        return new ChartRangeView(range.key(), startIndex, DEFAULT_CHART_RANGE.equals(range.key()), null, null);
    }

    private record ChartRange(String key, int months) {
    }

    public record ChartRangeView(String key, int startIndex, boolean selected, Integer peakIndex, Integer troughIndex) {
    }

    public record ClosingRangeView(
            String low, String high, String firstCloseDate, String lastCloseDate,
            boolean partialHistory, BigDecimal position, String formattedPosition) {
    }

    public record WeeklyAverageView(
            int period, int availableWeeks, String average, String distance, String trendKey) {
    }

}
