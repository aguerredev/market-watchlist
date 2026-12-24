package io.github.aguerredev.market_watchlist.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet.SectorAllocation;
import io.github.aguerredev.market_watchlist.factsheets.EtfFactsheet.SectorWeight;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AllocationComparisonTest {

    @Test
    void blendsMatchingSectorWeightsUsingTheSelectedAllocation() {
        var date = LocalDate.of(2026, 12, 21);
        var left = new SectorAllocation(date, List.of(new SectorWeight("Information Technology", new BigDecimal("0.30"))));
        var right = new SectorAllocation(date, List.of(new SectorWeight("information technology", new BigDecimal("0.20"))));

        assertEquals(List.of(new AllocationComparison.Row("Information Technology", "30%", "20%", "26%")),
                AllocationComparison.sectors(left, right, new BigDecimal("0.60"), Locale.US));
    }
}
