package com.manpower.compliance.entity;

import com.manpower.accounts.entity.User;
import com.manpower.common.crypto.EncryptedStringConverter;
import com.manpower.common.entity.TimestampedEntity;
import com.manpower.employees.entity.Employee;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * PIPA (個資法) §3/§11 data-subject rights self-service entry point. Actual handling
 * (especially deletion, which must be weighed against the Labor Standards Act §30
 * retention duty) happens via HR/DPO review -- this entity only needs to let a request
 * "come in and leave a trail."
 */
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "compliance_datasubjectrequest")
public class DataSubjectRequest extends TimestampedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @Enumerated(EnumType.STRING)
    @Column(name = "request_type", nullable = false, length = 20)
    private DataSubjectRequestType requestType;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(nullable = false)
    private String detail = "";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private DataSubjectRequestStatus status = DataSubjectRequestStatus.PENDING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resolved_by_id")
    private User resolvedBy;

    @Column(name = "resolved_at")
    private OffsetDateTime resolvedAt;

    @Column(name = "resolution_note", nullable = false)
    private String resolutionNote = "";

    public DataSubjectRequest(Employee employee, DataSubjectRequestType requestType, String detail) {
        this.employee = employee;
        this.requestType = requestType;
        this.detail = detail == null ? "" : detail;
    }
}
