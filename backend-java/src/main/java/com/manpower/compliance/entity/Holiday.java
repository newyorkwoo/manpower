package com.manpower.compliance.entity;

import com.manpower.common.entity.TimestampedEntity;
import com.manpower.organizations.entity.LegalEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Government holiday calendar, per legal entity -- admin-maintained, never hardcoded (dates shift yearly and include make-up workdays). */
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "compliance_holiday")
public class Holiday extends TimestampedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "legal_entity_id", nullable = false)
    private LegalEntity legalEntity;

    @Column(nullable = false)
    private LocalDate date;

    @Column(nullable = false)
    private String name;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    public Holiday(LegalEntity legalEntity, LocalDate date, String name) {
        this.legalEntity = legalEntity;
        this.date = date;
        this.name = name;
    }
}
