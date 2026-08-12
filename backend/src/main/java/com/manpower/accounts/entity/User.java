package com.manpower.accounts.entity;

import com.manpower.common.crypto.EncryptedStringConverter;
import com.manpower.common.entity.TimestampedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Login identity, deliberately decoupled from {@code employees.Employee} (an account
 * can exist before HR creates the employee record, or never gain one) -- mirrors the
 * Django project's same decoupling. No Django-style is_staff/is_superuser: "is this
 * user a super admin" is expressed entirely through a {@link Role#SUPER_ADMIN}
 * {@link RoleAssignment} row, not a redundant boolean flag here.
 */
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "accounts_user")
public class User extends TimestampedEntity {

    @Column(name = "employee_no", nullable = false, unique = true, length = 32)
    private String employeeNo;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "last_login_at")
    private OffsetDateTime lastLoginAt;

    @Column(name = "privacy_notice_ack_version", nullable = false, length = 20)
    private String privacyNoticeAckVersion = "";

    @Column(name = "privacy_notice_ack_at")
    private OffsetDateTime privacyNoticeAckAt;

    @Column(name = "mfa_enabled", nullable = false)
    private boolean mfaEnabled = false;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "mfa_secret", nullable = false)
    private String mfaSecret = "";

    public User(String employeeNo, String passwordHash) {
        this.employeeNo = employeeNo;
        this.passwordHash = passwordHash;
    }
}
