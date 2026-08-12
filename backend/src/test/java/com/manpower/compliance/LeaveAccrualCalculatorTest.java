package com.manpower.compliance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.manpower.compliance.service.LeaveAccrualCalculator;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class LeaveAccrualCalculatorTest {

    @Test
    void seniorityTableMatchesLaborStandardsActSection38() {
        assertThat(LeaveAccrualCalculator.daysForWholeYears(1)).isEqualByComparingTo("7");
        assertThat(LeaveAccrualCalculator.daysForWholeYears(2)).isEqualByComparingTo("10");
        assertThat(LeaveAccrualCalculator.daysForWholeYears(3)).isEqualByComparingTo("14");
        assertThat(LeaveAccrualCalculator.daysForWholeYears(4)).isEqualByComparingTo("14");
        assertThat(LeaveAccrualCalculator.daysForWholeYears(5)).isEqualByComparingTo("15");
        assertThat(LeaveAccrualCalculator.daysForWholeYears(9)).isEqualByComparingTo("15");
        assertThat(LeaveAccrualCalculator.daysForWholeYears(10)).isEqualByComparingTo("16");
        assertThat(LeaveAccrualCalculator.daysForWholeYears(15)).isEqualByComparingTo("21");
        assertThat(LeaveAccrualCalculator.daysForWholeYears(24)).isEqualByComparingTo("30");
        assertThat(LeaveAccrualCalculator.daysForWholeYears(30)).isEqualByComparingTo("30");
    }

    @Test
    void rejectsLessThanOneWholeYear() {
        assertThatThrownBy(() -> LeaveAccrualCalculator.daysForWholeYears(0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void noPeriodsBeforeSixMonthsOfService() {
        LocalDate hireDate = LocalDate.of(2025, 1, 1);
        var periods = LeaveAccrualCalculator.annualLeavePeriods(hireDate, hireDate.plusMonths(3));

        assertThat(periods).isEmpty();
    }

    @Test
    void sixMonthThreeDayPeriodAppearsAfterHalfAYear() {
        LocalDate hireDate = LocalDate.of(2025, 1, 1);
        var periods = LeaveAccrualCalculator.annualLeavePeriods(hireDate, hireDate.plusMonths(7));

        assertThat(periods).hasSize(1);
        assertThat(periods.get(0).days()).isEqualByComparingTo("3");
        assertThat(periods.get(0).start()).isEqualTo(hireDate.plusMonths(6));
    }

    @Test
    void anniversaryPeriodsAccumulateOverMultipleYears() {
        LocalDate hireDate = LocalDate.of(2020, 1, 1);
        var periods = LeaveAccrualCalculator.annualLeavePeriods(hireDate, hireDate.plusYears(3).plusDays(1));

        // 6-month/3-day period + year-1, year-2, year-3 anniversary periods
        assertThat(periods).hasSize(4);
        assertThat(periods.get(1).days()).isEqualByComparingTo("7");
        assertThat(periods.get(2).days()).isEqualByComparingTo("10");
        assertThat(periods.get(3).days()).isEqualByComparingTo("14");
    }
}
