package com.manpower.compliance.service;

import com.manpower.compliance.repository.HolidayRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class WorkdaysService {

    private final HolidayRepository holidayRepository;

    public WorkdaysService(HolidayRepository holidayRepository) {
        this.holidayRepository = holidayRepository;
    }

    /** Working days in [startDate, endDate], excluding weekends and that legal entity's active holidays. */
    public int countWorkingDays(LocalDate startDate, LocalDate endDate, UUID legalEntityId) {
        Set<LocalDate> holidayDates = holidayRepository
                .findByLegalEntityIdAndActiveTrueAndDateBetween(legalEntityId, startDate, endDate)
                .stream()
                .map(com.manpower.compliance.entity.Holiday::getDate)
                .collect(Collectors.toSet());

        int count = 0;
        for (LocalDate current = startDate; !current.isAfter(endDate); current = current.plusDays(1)) {
            boolean isWeekend = current.getDayOfWeek() == DayOfWeek.SATURDAY || current.getDayOfWeek() == DayOfWeek.SUNDAY;
            if (!isWeekend && !holidayDates.contains(current)) {
                count++;
            }
        }
        return count;
    }
}
