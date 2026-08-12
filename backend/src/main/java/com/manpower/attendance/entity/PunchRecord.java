package com.manpower.attendance.entity;

import com.manpower.accounts.entity.User;
import com.manpower.common.entity.TimestampedEntity;
import com.manpower.employees.entity.Employee;
import com.manpower.locations.entity.Location;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Point;

/**
 * A punch record is ALWAYS kept, even when anomalous -- only mock-location detection
 * (attendance.service.PunchService) rejects the request outright and creates no row.
 * Every other anomaly is recorded, never blocked, per the Labor Standards Act §30
 * record-keeping duty. Mirrors the Django project's PunchRecord exactly.
 *
 * {@code timestamp} is server-authoritative (set once, here, at construction --
 * never client-supplied, never edited even by a correction). A manual correction
 * writes the employee's claimed actual time to {@code effectiveTimestamp} instead;
 * {@link #effectiveAt()} is the single definition of "the time this punch actually
 * represents" for business logic (reports, Phase B7, must use the same COALESCE).
 */
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "attendance_punchrecord")
public class PunchRecord extends TimestampedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "location_id", nullable = false)
    private Location location;

    @Enumerated(EnumType.STRING)
    @Column(name = "punch_type", nullable = false, length = 16)
    private PunchType punchType;

    @Column(nullable = false)
    private OffsetDateTime timestamp = OffsetDateTime.now();

    @Column(name = "effective_timestamp")
    private OffsetDateTime effectiveTimestamp;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private PunchSource source = PunchSource.REALTIME;

    @Column(nullable = false, columnDefinition = "geography(Point,4326)")
    private Point point;

    @Column(name = "gps_accuracy_meters")
    private Double gpsAccuracyMeters;

    @Column(name = "device_id", nullable = false)
    private String deviceId;

    @Column(name = "device_timestamp")
    private OffsetDateTime deviceTimestamp;

    @Column(name = "is_within_fence", nullable = false)
    private boolean withinFence;

    @Column(name = "is_authorized_location", nullable = false)
    private boolean authorizedLocation;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "anomaly_reasons", columnDefinition = "character varying(32)[]")
    private List<String> anomalyReasons = new ArrayList<>();

    @Column(name = "is_anomaly", nullable = false)
    private boolean anomaly = false;

    @Column(name = "is_reviewed", nullable = false)
    private boolean reviewed = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by_id")
    private User reviewedBy;

    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;

    @Column(name = "review_note", nullable = false)
    private String reviewNote = "";

    public PunchRecord(Employee employee, Location location, PunchType punchType, Point point) {
        this.employee = employee;
        this.location = location;
        this.punchType = punchType;
        this.point = point;
    }

    public OffsetDateTime effectiveAt() {
        return effectiveTimestamp != null ? effectiveTimestamp : timestamp;
    }
}
