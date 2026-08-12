package com.manpower.common.entity;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

/**
 * Base for temporally-scoped rows (role assignments, org units, location grants, ...).
 * Mirrors the Django project's {@code EffectiveDateModel} abstract base and its
 * {@code active(as_of)} queryset filter -- see {@link EffectiveDateSpecifications}.
 */
@Getter
@Setter
@MappedSuperclass
public abstract class EffectiveDateEntity extends TimestampedEntity {

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom = LocalDate.now();

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    public boolean isActiveAsOf(LocalDate asOf) {
        return !effectiveFrom.isAfter(asOf) && (effectiveTo == null || !effectiveTo.isBefore(asOf));
    }
}
