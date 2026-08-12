package com.manpower.compliance.service;

import com.manpower.compliance.entity.DayType;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.List;

/**
 * Labor Standards Act §24/§39 minimum overtime pay tiers, pure calculation (no DB).
 * multiplier is relative to the normal workday hourly rate:
 * - Workday overtime: first 2h @4/3, next 2h @5/3
 * - Rest-day work: first 2h @4/3, next 6h @5/3, beyond 8h @8/3
 * - Holiday/mandatory-rest-day work: first 8h @2x, remainder as workday overtime
 */
public final class OvertimePayCalculator {

    private static final MathContext PRECISION = new MathContext(20);

    private OvertimePayCalculator() {
    }

    public record BreakdownItem(BigDecimal hours, BigDecimal multiplier) {
    }

    public static List<BreakdownItem> multiplierBreakdown(BigDecimal hours, DayType dayType) {
        List<BreakdownItem> breakdown = new ArrayList<>();

        switch (dayType) {
            case WORKDAY -> {
                BigDecimal first = hours.min(new BigDecimal("2"));
                breakdown.add(new BreakdownItem(first, fraction(4, 3)));
                BigDecimal remaining = hours.subtract(first);
                if (remaining.signum() > 0) {
                    breakdown.add(new BreakdownItem(remaining, fraction(5, 3)));
                }
            }
            case REST_DAY -> {
                BigDecimal first = hours.min(new BigDecimal("2"));
                breakdown.add(new BreakdownItem(first, fraction(4, 3)));
                BigDecimal remaining = hours.subtract(first);
                if (remaining.signum() > 0) {
                    BigDecimal second = remaining.min(new BigDecimal("6"));
                    breakdown.add(new BreakdownItem(second, fraction(5, 3)));
                    remaining = remaining.subtract(second);
                }
                if (remaining.signum() > 0) {
                    breakdown.add(new BreakdownItem(remaining, fraction(8, 3)));
                }
            }
            case HOLIDAY -> {
                BigDecimal first = hours.min(new BigDecimal("8"));
                breakdown.add(new BreakdownItem(first, new BigDecimal("2")));
                BigDecimal remaining = hours.subtract(first);
                if (remaining.signum() > 0) {
                    breakdown.addAll(multiplierBreakdown(remaining, DayType.WORKDAY));
                }
            }
        }

        return breakdown;
    }

    public static BigDecimal totalMultiplier(BigDecimal hours, DayType dayType) {
        return multiplierBreakdown(hours, dayType).stream()
                .map(item -> item.hours().multiply(item.multiplier(), PRECISION))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal fraction(int numerator, int denominator) {
        return new BigDecimal(numerator).divide(new BigDecimal(denominator), PRECISION);
    }
}
