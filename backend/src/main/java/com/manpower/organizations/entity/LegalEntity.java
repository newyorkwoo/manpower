package com.manpower.organizations.entity;

import com.manpower.common.entity.EffectiveDateEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "organizations_legalentity")
public class LegalEntity extends EffectiveDateEntity {

    @Column(nullable = false, unique = true, length = 32)
    private String code;

    @Column(nullable = false)
    private String name;

    @Column(name = "tax_id", nullable = false, length = 8)
    private String taxId;

    @Column(name = "labor_insurance_unit_code", nullable = false, length = 32)
    private String laborInsuranceUnitCode = "";

    @Column(nullable = false)
    private String address = "";

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    public LegalEntity(String code, String name, String taxId) {
        this.code = code;
        this.name = name;
        this.taxId = taxId;
    }
}
