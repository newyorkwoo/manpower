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
@Table(name = "organizations_jobgroup")
public class JobGroup extends EffectiveDateEntity {

    @Column(nullable = false, unique = true, length = 32)
    private String code;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String description = "";

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    public JobGroup(String code, String name) {
        this.code = code;
        this.name = name;
    }
}
