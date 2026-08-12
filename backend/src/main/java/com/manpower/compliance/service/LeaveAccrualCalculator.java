package com.manpower.compliance.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;

/**
 * Labor Standards Act §38 seniority-based annual leave formula -- pure calculation, no
 * DB writes (writing LeaveBalance rows is leave.service's job; see
 * leave.service.AnnualLeaveSyncService for why that ownership split matters).
 */
public final class LeaveAccrualCalculator {

    private LeaveAccrualCalculator() {
    }

    public record AccrualPeriod(LocalDate start, LocalDate end, BigDecimal days) {
    }

    /** Days for having completed {@code wholeYears} full years of service (the 6-month/3-day rule is handled separately in {@link #annualLeavePeriods}). */
    public static BigDecimal daysForWholeYears(int wholeYears) {
        if (wholeYears < 1) {
            throw new IllegalArgumentException("wholeYears must be >= 1");
        }
        if (wholeYears < 2) {
            return new BigDecimal("7");
        }
        if (wholeYears < 3) {
            return new BigDecimal("10");
        }
        if (wholeYears < 5) {
            return new BigDecimal("14");
        }
        if (wholeYears < 10) {
            return new BigDecimal("15");
        }
        int extraYears = wholeYears - 9;
        BigDecimal capped = new BigDecimal("15").add(BigDecimal.valueOf(extraYears));
        return capped.min(new BigDecimal("30"));
    }

    /** Every accrual period that has started as of {@code asOf}, anniversary-based. */
    public static List<AccrualPeriod> annualLeavePeriods(LocalDate hireDate, LocalDate asOf) {
        List<AccrualPeriod> periods = new ArrayList<>();

        LocalDate sixMonthMark = hireDate.plus(Period.ofMonths(6));
        LocalDate oneYearMark = hireDate.plus(Period.ofYears(1));
        if (!asOf.isBefore(sixMonthMark)) {
            periods.add(new AccrualPeriod(sixMonthMark, oneYearMark, new BigDecimal("3")));
        }

        int wholeYears = 1;
        while (true) {
            LocalDate periodStart = hireDate.plus(Period.ofYears(wholeYears));
            if (periodStart.isAfter(asOf)) {
                break;
            }
            LocalDate periodEnd = hireDate.plus(Period.ofYears(wholeYears + 1));
            periods.add(new AccrualPeriod(periodStart, periodEnd, daysForWholeYears(wholeYears)));
            wholeYears++;
        }

        return periods;
    }
}
