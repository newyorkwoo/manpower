package com.manpower.compliance.web;

import com.manpower.accounts.security.RoleGuard;
import com.manpower.compliance.dto.HolidayRequest;
import com.manpower.compliance.dto.HolidayResponse;
import com.manpower.compliance.entity.Holiday;
import com.manpower.compliance.repository.HolidayRepository;
import com.manpower.common.exception.ResourceNotFoundException;
import com.manpower.organizations.repository.LegalEntityRepository;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Admin-only; matches the Django project's HolidayViewSet(ModelViewSet, IsAdminRole). */
@RestController
@RequestMapping("/api/holidays")
public class HolidayController {

    private final HolidayRepository holidayRepository;
    private final LegalEntityRepository legalEntityRepository;
    private final RoleGuard roleGuard;

    public HolidayController(HolidayRepository holidayRepository, LegalEntityRepository legalEntityRepository, RoleGuard roleGuard) {
        this.holidayRepository = holidayRepository;
        this.legalEntityRepository = legalEntityRepository;
        this.roleGuard = roleGuard;
    }

    @GetMapping
    public Page<HolidayResponse> list(Pageable pageable) {
        roleGuard.requireAdmin();
        return holidayRepository.findAll(pageable).map(HolidayController::toResponse);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public HolidayResponse create(@Valid @RequestBody HolidayRequest request) {
        roleGuard.requireAdmin();
        var legalEntity = legalEntityRepository.findById(request.legalEntityId())
                .orElseThrow(() -> new ResourceNotFoundException("Legal entity not found: " + request.legalEntityId()));
        return toResponse(holidayRepository.save(new Holiday(legalEntity, request.date(), request.name())));
    }

    private static HolidayResponse toResponse(Holiday holiday) {
        return new HolidayResponse(holiday.getId(), holiday.getLegalEntity().getId(), holiday.getDate(), holiday.getName(), holiday.isActive());
    }
}
