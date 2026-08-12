package com.manpower.compliance;

import static org.assertj.core.api.Assertions.assertThat;

import com.manpower.AbstractIntegrationTest;
import com.manpower.compliance.entity.Holiday;
import com.manpower.compliance.repository.HolidayRepository;
import com.manpower.compliance.service.WorkdaysService;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.LegalEntityRepository;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class WorkdaysServiceTest extends AbstractIntegrationTest {

    @Autowired
    private WorkdaysService workdaysService;
    @Autowired
    private LegalEntityRepository legalEntityRepository;
    @Autowired
    private HolidayRepository holidayRepository;

    @Test
    void aFullMondayToFridayWeekIsFiveWorkingDays() {
        LegalEntity le = legalEntityRepository.save(new LegalEntity("WD-LE-1", "Co", "12345678"));

        // 2026-08-10 is a Monday.
        int days = workdaysService.countWorkingDays(LocalDate.of(2026, 8, 10), LocalDate.of(2026, 8, 14), le.getId());

        assertThat(days).isEqualTo(5);
    }

    @Test
    void aFullWeekIncludingTheWeekendIsStillFiveWorkingDays() {
        LegalEntity le = legalEntityRepository.save(new LegalEntity("WD-LE-2", "Co", "12345678"));

        int days = workdaysService.countWorkingDays(LocalDate.of(2026, 8, 10), LocalDate.of(2026, 8, 16), le.getId());

        assertThat(days).isEqualTo(5);
    }

    @Test
    void anActiveHolidayInRangeIsExcluded() {
        LegalEntity le = legalEntityRepository.save(new LegalEntity("WD-LE-3", "Co", "12345678"));
        holidayRepository.save(new Holiday(le, LocalDate.of(2026, 8, 12), "Test Holiday"));

        int days = workdaysService.countWorkingDays(LocalDate.of(2026, 8, 10), LocalDate.of(2026, 8, 14), le.getId());

        assertThat(days).isEqualTo(4);
    }

    @Test
    void holidaysBelongingToADifferentLegalEntityDoNotApply() {
        LegalEntity le1 = legalEntityRepository.save(new LegalEntity("WD-LE-4", "Co 1", "12345678"));
        LegalEntity le2 = legalEntityRepository.save(new LegalEntity("WD-LE-5", "Co 2", "87654321"));
        holidayRepository.save(new Holiday(le2, LocalDate.of(2026, 8, 12), "Other Entity Holiday"));

        int days = workdaysService.countWorkingDays(LocalDate.of(2026, 8, 10), LocalDate.of(2026, 8, 14), le1.getId());

        assertThat(days).isEqualTo(5);
    }
}
