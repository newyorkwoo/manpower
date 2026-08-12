package com.manpower.common.entity;

import java.time.LocalDate;
import org.springframework.data.jpa.domain.Specification;

/** Reusable "active as of a given date" predicate for every {@link EffectiveDateEntity} subclass. */
public final class EffectiveDateSpecifications {

    private EffectiveDateSpecifications() {
    }

    public static <T extends EffectiveDateEntity> Specification<T> activeAsOf(LocalDate asOf) {
        return (root, query, cb) -> cb.and(
                cb.lessThanOrEqualTo(root.get("effectiveFrom"), asOf),
                cb.or(
                        cb.isNull(root.get("effectiveTo")),
                        cb.greaterThanOrEqualTo(root.get("effectiveTo"), asOf)));
    }
}
