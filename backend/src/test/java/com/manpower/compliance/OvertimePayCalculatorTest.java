package com.manpower.compliance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.manpower.compliance.entity.DayType;
import com.manpower.compliance.service.OvertimePayCalculator;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class OvertimePayCalculatorTest {

    @Test
    void workdayOvertimeIsFourThirdsForFirstTwoHoursThenFiveThirds() {
        var breakdown = OvertimePayCalculator.multiplierBreakdown(new BigDecimal("3"), DayType.WORKDAY);

        assertThat(breakdown).hasSize(2);
        assertThat(breakdown.get(0).hours()).isEqualByComparingTo("2");
        assertThat(breakdown.get(0).multiplier().doubleValue()).isCloseTo(4.0 / 3, within(1e-10));
        assertThat(breakdown.get(1).hours()).isEqualByComparingTo("1");
    }

    @Test
    void restDayWorkEscalatesThroughThreeTiers() {
        var breakdown = OvertimePayCalculator.multiplierBreakdown(new BigDecimal("10"), DayType.REST_DAY);

        assertThat(breakdown).hasSize(3);
        assertThat(breakdown.get(0).hours()).isEqualByComparingTo("2");
        assertThat(breakdown.get(1).hours()).isEqualByComparingTo("6");
        assertThat(breakdown.get(2).hours()).isEqualByComparingTo("2");
        assertThat(breakdown.get(2).multiplier().doubleValue()).isCloseTo(8.0 / 3, within(1e-10));
    }

    @Test
    void holidayWorkIsDoubleForFirstEightHoursThenFallsBackToWorkdayTiers() {
        var breakdown = OvertimePayCalculator.multiplierBreakdown(new BigDecimal("10"), DayType.HOLIDAY);

        assertThat(breakdown.get(0).hours()).isEqualByComparingTo("8");
        assertThat(breakdown.get(0).multiplier()).isEqualByComparingTo("2");
        assertThat(breakdown.get(1).hours()).isEqualByComparingTo("2");
    }

    @Test
    void holidayWorkWithinEightHoursHasOnlyOneTier() {
        var breakdown = OvertimePayCalculator.multiplierBreakdown(new BigDecimal("5"), DayType.HOLIDAY);

        assertThat(breakdown).hasSize(1);
        assertThat(breakdown.get(0).multiplier()).isEqualByComparingTo("2");
    }
}
