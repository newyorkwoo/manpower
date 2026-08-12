-- Baseline schema for the Spring Boot rewrite.
--
-- Derived from the existing Postgres database (pg_dump --schema-only against the
-- Django-managed dev DB) so that existing dev/demo data keeps working unchanged after
-- the backend language cutover. Table/column names are kept identical to the Django
-- schema for the same reason.
--
-- Deliberately NOT carried over from the Django schema: django_migrations,
-- django_content_type, django_admin_log, django_session, auth_group*, auth_permission,
-- axes_* (django-axes), accounts_user_groups / accounts_user_user_permissions. These are
-- Django/DRF-specific infrastructure (admin site, session auth, django-axes lockout,
-- PermissionsMixin groups) with no equivalent in the Java stack, which uses Redis-backed
-- login-attempt tracking and its own RoleAssignment-based RBAC instead.
--
-- approvals_approvalflow and audit_auditlog previously used Django's GenericForeignKey
-- (content_type_id + object_id) to point at an arbitrary target row. There is no direct
-- JPA equivalent, so the two tables use different, deliberately different strategies:
--   - approvals_approvalflow: a fixed, small set of 3 possible target types, so it gets
--     3 typed nullable FK columns + an XOR check constraint (same pattern already used
--     elsewhere in this schema, e.g. accounts_roleassignment's scope columns). This flow
--     OWNS the relationship; the target tables no longer carry their own
--     approval_flow_id column, avoiding storing the same relationship on both sides.
--   - audit_auditlog: can target dozens of different entity types over the life of the
--     system, so it keeps a loose (target_type, target_id) pair with NO foreign key
--     constraint -- exactly like the Django version's GenericForeignKey, which also had
--     no DB-level FK. An audit trail must survive deletion of the row it describes.

CREATE EXTENSION IF NOT EXISTS postgis;

-- ============================================================================
-- Tables
-- ============================================================================

CREATE TABLE organizations_legalentity (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    effective_from date NOT NULL,
    effective_to date,
    code varchar(32) NOT NULL UNIQUE,
    name varchar(255) NOT NULL,
    tax_id varchar(8) NOT NULL,
    labor_insurance_unit_code varchar(32) NOT NULL,
    address varchar(255) NOT NULL,
    is_active boolean NOT NULL,
    CONSTRAINT organizations_legalentity_effective_to_gte_from
        CHECK (effective_to IS NULL OR effective_to >= effective_from)
);

CREATE TABLE organizations_jobgroup (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    effective_from date NOT NULL,
    effective_to date,
    code varchar(32) NOT NULL UNIQUE,
    name varchar(255) NOT NULL,
    description text NOT NULL,
    is_active boolean NOT NULL,
    CONSTRAINT organizations_jobgroup_effective_to_gte_from
        CHECK (effective_to IS NULL OR effective_to >= effective_from)
);

CREATE TABLE organizations_department (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    effective_from date NOT NULL,
    effective_to date,
    legal_entity_id uuid NOT NULL,
    code varchar(32) NOT NULL,
    name varchar(255) NOT NULL,
    parent_id uuid,
    manager_id uuid,
    is_active boolean NOT NULL,
    CONSTRAINT organizations_department_effective_to_gte_from
        CHECK (effective_to IS NULL OR effective_to >= effective_from),
    CONSTRAINT organizations_department_unique_code UNIQUE (legal_entity_id, code)
);

CREATE TABLE accounts_user (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    employee_no varchar(32) NOT NULL UNIQUE,
    password_hash text NOT NULL,
    is_active boolean NOT NULL,
    last_login_at timestamptz,
    privacy_notice_ack_version varchar(20) NOT NULL DEFAULT '',
    privacy_notice_ack_at timestamptz,
    mfa_enabled boolean NOT NULL DEFAULT false,
    mfa_secret text NOT NULL DEFAULT ''
);

CREATE TABLE accounts_roleassignment (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    effective_from date NOT NULL,
    effective_to date,
    user_id uuid NOT NULL,
    role varchar(16) NOT NULL,
    scope_type varchar(16) NOT NULL,
    legal_entity_id uuid,
    department_id uuid,
    granted_by_id uuid,
    granted_at timestamptz NOT NULL,
    CONSTRAINT accounts_roleassignment_effective_to_gte_from
        CHECK (effective_to IS NULL OR effective_to >= effective_from),
    CONSTRAINT accounts_roleassignment_scope_consistency CHECK (
        (department_id IS NULL AND legal_entity_id IS NULL AND scope_type = 'COMPANY_WIDE')
        OR (department_id IS NULL AND legal_entity_id IS NOT NULL AND scope_type = 'LEGAL_ENTITY')
        OR (department_id IS NOT NULL AND legal_entity_id IS NULL AND scope_type = 'DEPARTMENT')
        OR (department_id IS NULL AND legal_entity_id IS NULL AND scope_type = 'SELF')
    )
);

CREATE TABLE employees_employee (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    user_id uuid UNIQUE,
    employee_no varchar(32) NOT NULL UNIQUE,
    legal_entity_id uuid NOT NULL,
    department_id uuid NOT NULL,
    job_group_id uuid,
    manager_id uuid,
    name varchar(255) NOT NULL,
    national_id text NOT NULL,
    national_id_index varchar(64) NOT NULL UNIQUE,
    hire_date date NOT NULL,
    termination_date date,
    employment_status varchar(16) NOT NULL,
    is_active boolean NOT NULL
);

CREATE TABLE locations_location (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    effective_from date NOT NULL,
    effective_to date,
    legal_entity_id uuid NOT NULL,
    code varchar(32) NOT NULL UNIQUE,
    name varchar(255) NOT NULL,
    address varchar(255) NOT NULL,
    point geography(Point,4326) NOT NULL,
    fence_type varchar(16) NOT NULL,
    fence_radius_meters integer,
    fence_polygon geography(Polygon,4326),
    aux_verification_required boolean NOT NULL DEFAULT false,
    aux_logic varchar(8),
    wifi_bssid_whitelist varchar(17)[] NOT NULL DEFAULT '{}',
    ip_whitelist varchar(64)[] NOT NULL DEFAULT '{}',
    nfc_tag_id varchar(64),
    qr_code_enabled boolean NOT NULL DEFAULT false,
    is_active boolean NOT NULL,
    CONSTRAINT locations_location_effective_to_gte_from
        CHECK (effective_to IS NULL OR effective_to >= effective_from),
    CONSTRAINT locations_location_fence_radius_meters_check
        CHECK (fence_radius_meters IS NULL OR fence_radius_meters >= 0),
    CONSTRAINT locations_location_fence_consistency CHECK (
        (fence_type = 'CIRCLE' AND fence_radius_meters IS NOT NULL AND fence_polygon IS NULL)
        OR (fence_type = 'POLYGON' AND fence_polygon IS NOT NULL AND fence_radius_meters IS NULL)
    ),
    CONSTRAINT locations_location_aux_logic_consistency CHECK (
        (aux_verification_required = false AND aux_logic IS NULL)
        OR (aux_verification_required = true AND aux_logic IS NOT NULL)
    )
);

CREATE TABLE locations_locationgrouppermission (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    effective_from date NOT NULL,
    effective_to date,
    location_id uuid NOT NULL,
    department_id uuid,
    job_group_id uuid,
    granted_by_id uuid,
    granted_at timestamptz NOT NULL,
    CONSTRAINT locations_locationgrouppermission_effective_to_gte_from
        CHECK (effective_to IS NULL OR effective_to >= effective_from),
    CONSTRAINT locations_locationgrouppermission_target_xor CHECK (
        (department_id IS NOT NULL AND job_group_id IS NULL)
        OR (department_id IS NULL AND job_group_id IS NOT NULL)
    )
);

CREATE TABLE locations_employeelocationpermission (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    effective_from date NOT NULL,
    effective_to date,
    employee_id uuid NOT NULL,
    location_id uuid NOT NULL,
    is_primary boolean NOT NULL DEFAULT false,
    permission_source varchar(16) NOT NULL,
    grant_type varchar(8) NOT NULL,
    source_group_permission_id uuid,
    granted_by_id uuid,
    granted_at timestamptz NOT NULL,
    CONSTRAINT locations_employeelocationpermission_effective_to_gte_from
        CHECK (effective_to IS NULL OR effective_to >= effective_from)
);

CREATE TABLE attendance_punchrecord (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    employee_id uuid NOT NULL,
    location_id uuid NOT NULL,
    punch_type varchar(16) NOT NULL,
    "timestamp" timestamptz NOT NULL,
    effective_timestamp timestamptz,
    source varchar(32) NOT NULL,
    point geography(Point,4326) NOT NULL,
    gps_accuracy_meters double precision,
    device_id varchar(255) NOT NULL,
    device_timestamp timestamptz,
    is_within_fence boolean NOT NULL,
    is_authorized_location boolean NOT NULL,
    anomaly_reasons varchar(32)[] NOT NULL DEFAULT '{}',
    is_anomaly boolean NOT NULL DEFAULT false,
    is_reviewed boolean NOT NULL DEFAULT false,
    reviewed_by_id uuid,
    reviewed_at timestamptz,
    review_note text NOT NULL DEFAULT ''
);

CREATE TABLE attendance_devicebinding (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    employee_id uuid NOT NULL,
    device_id varchar(255) NOT NULL,
    is_active boolean NOT NULL DEFAULT true,
    bound_at timestamptz NOT NULL,
    unbound_at timestamptz,
    unbound_by_id uuid
);

CREATE TABLE approvals_approvalflow (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    submitted_by_id uuid NOT NULL,
    submitted_at timestamptz NOT NULL,
    status varchar(16) NOT NULL,
    leave_request_id uuid UNIQUE,
    overtime_request_id uuid UNIQUE,
    punch_correction_request_id uuid UNIQUE,
    CONSTRAINT approvals_approvalflow_target_xor CHECK (
        (CASE WHEN leave_request_id IS NOT NULL THEN 1 ELSE 0 END
       + CASE WHEN overtime_request_id IS NOT NULL THEN 1 ELSE 0 END
       + CASE WHEN punch_correction_request_id IS NOT NULL THEN 1 ELSE 0 END) = 1
    )
);

CREATE TABLE attendance_punchcorrectionrequest (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    employee_id uuid NOT NULL,
    action varchar(16) NOT NULL,
    target_punch_record_id uuid,
    location_id uuid NOT NULL,
    punch_type varchar(16) NOT NULL,
    corrected_timestamp timestamptz NOT NULL,
    reason text NOT NULL,
    status varchar(16) NOT NULL,
    CONSTRAINT attendance_correction_target_matches_action CHECK (
        (action = 'MODIFY' AND target_punch_record_id IS NOT NULL)
        OR (action = 'ADD' AND target_punch_record_id IS NULL)
    )
);

CREATE TABLE approvals_approvalstep (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    approval_flow_id uuid NOT NULL,
    step_order integer NOT NULL CHECK (step_order >= 0),
    approver_id uuid NOT NULL,
    delegated_from_id uuid,
    status varchar(16) NOT NULL,
    acted_at timestamptz,
    comment text NOT NULL DEFAULT '',
    CONSTRAINT approvals_step_unique_order UNIQUE (approval_flow_id, step_order)
);

CREATE TABLE approvals_approverdelegation (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    effective_from date NOT NULL,
    effective_to date,
    delegator_id uuid NOT NULL,
    delegate_id uuid NOT NULL,
    reason text NOT NULL DEFAULT '',
    CONSTRAINT approvals_approverdelegation_effective_to_gte_from
        CHECK (effective_to IS NULL OR effective_to >= effective_from)
);

CREATE TABLE leave_leavetype (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    code varchar(32) NOT NULL UNIQUE,
    name varchar(255) NOT NULL,
    is_paid boolean NOT NULL DEFAULT true,
    requires_approval boolean NOT NULL DEFAULT true,
    is_active boolean NOT NULL DEFAULT true
);

CREATE TABLE leave_leavebalance (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    employee_id uuid NOT NULL,
    leave_type_id uuid NOT NULL,
    period_start date NOT NULL,
    period_end date NOT NULL,
    granted_days numeric(5,2) NOT NULL,
    used_days numeric(5,2) NOT NULL DEFAULT 0,
    CONSTRAINT leave_balance_period_valid CHECK (period_end >= period_start),
    CONSTRAINT leave_balance_unique_period UNIQUE (employee_id, leave_type_id, period_start)
);

CREATE TABLE leave_leaverequest (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    employee_id uuid NOT NULL,
    leave_type_id uuid NOT NULL,
    start_date date NOT NULL,
    end_date date NOT NULL,
    days numeric(5,2) NOT NULL,
    reason text NOT NULL DEFAULT '',
    status varchar(16) NOT NULL,
    CONSTRAINT leave_request_date_range_valid CHECK (end_date >= start_date)
);

CREATE TABLE leave_overtimerequest (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    employee_id uuid NOT NULL,
    date date NOT NULL,
    start_time time NOT NULL,
    end_time time NOT NULL,
    hours numeric(4,2) NOT NULL,
    day_type varchar(16) NOT NULL,
    pay_multiplier_breakdown jsonb NOT NULL DEFAULT '[]',
    total_pay_multiplier numeric(6,3),
    reason text NOT NULL DEFAULT '',
    status varchar(16) NOT NULL,
    CONSTRAINT overtime_request_time_range_valid CHECK (end_time > start_time)
);

CREATE TABLE compliance_holiday (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    legal_entity_id uuid NOT NULL,
    date date NOT NULL,
    name varchar(255) NOT NULL,
    is_active boolean NOT NULL DEFAULT true,
    CONSTRAINT compliance_holiday_unique_date UNIQUE (legal_entity_id, date)
);

CREATE TABLE compliance_datasubjectrequest (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    employee_id uuid NOT NULL,
    request_type varchar(20) NOT NULL,
    detail text NOT NULL DEFAULT '',
    status varchar(16) NOT NULL,
    resolved_by_id uuid,
    resolved_at timestamptz,
    resolution_note text NOT NULL DEFAULT ''
);

CREATE TABLE audit_auditlog (
    id uuid PRIMARY KEY,
    "timestamp" timestamptz NOT NULL,
    actor_id uuid,
    action_type varchar(32) NOT NULL,
    target_type varchar(64) NOT NULL,
    target_id uuid NOT NULL,
    old_value jsonb,
    new_value jsonb,
    reason text NOT NULL DEFAULT '',
    ip_address varchar(45),
    user_agent text NOT NULL DEFAULT ''
);

-- ============================================================================
-- Foreign keys (added after all tables exist, since several are mutually referential
-- -- e.g. organizations_department.manager_id -> employees_employee,
-- employees_employee.department_id -> organizations_department)
-- ============================================================================

ALTER TABLE organizations_department
    ADD CONSTRAINT fk_department_legal_entity FOREIGN KEY (legal_entity_id) REFERENCES organizations_legalentity(id),
    ADD CONSTRAINT fk_department_parent FOREIGN KEY (parent_id) REFERENCES organizations_department(id),
    ADD CONSTRAINT fk_department_manager FOREIGN KEY (manager_id) REFERENCES employees_employee(id);

ALTER TABLE accounts_roleassignment
    ADD CONSTRAINT fk_roleassignment_user FOREIGN KEY (user_id) REFERENCES accounts_user(id),
    ADD CONSTRAINT fk_roleassignment_legal_entity FOREIGN KEY (legal_entity_id) REFERENCES organizations_legalentity(id),
    ADD CONSTRAINT fk_roleassignment_department FOREIGN KEY (department_id) REFERENCES organizations_department(id),
    ADD CONSTRAINT fk_roleassignment_granted_by FOREIGN KEY (granted_by_id) REFERENCES accounts_user(id);

ALTER TABLE employees_employee
    ADD CONSTRAINT fk_employee_user FOREIGN KEY (user_id) REFERENCES accounts_user(id),
    ADD CONSTRAINT fk_employee_legal_entity FOREIGN KEY (legal_entity_id) REFERENCES organizations_legalentity(id),
    ADD CONSTRAINT fk_employee_department FOREIGN KEY (department_id) REFERENCES organizations_department(id),
    ADD CONSTRAINT fk_employee_job_group FOREIGN KEY (job_group_id) REFERENCES organizations_jobgroup(id),
    ADD CONSTRAINT fk_employee_manager FOREIGN KEY (manager_id) REFERENCES employees_employee(id);

ALTER TABLE locations_location
    ADD CONSTRAINT fk_location_legal_entity FOREIGN KEY (legal_entity_id) REFERENCES organizations_legalentity(id);

ALTER TABLE locations_locationgrouppermission
    ADD CONSTRAINT fk_locationgroup_location FOREIGN KEY (location_id) REFERENCES locations_location(id),
    ADD CONSTRAINT fk_locationgroup_department FOREIGN KEY (department_id) REFERENCES organizations_department(id),
    ADD CONSTRAINT fk_locationgroup_job_group FOREIGN KEY (job_group_id) REFERENCES organizations_jobgroup(id),
    ADD CONSTRAINT fk_locationgroup_granted_by FOREIGN KEY (granted_by_id) REFERENCES accounts_user(id);

ALTER TABLE locations_employeelocationpermission
    ADD CONSTRAINT fk_elp_employee FOREIGN KEY (employee_id) REFERENCES employees_employee(id),
    ADD CONSTRAINT fk_elp_location FOREIGN KEY (location_id) REFERENCES locations_location(id),
    ADD CONSTRAINT fk_elp_source_group FOREIGN KEY (source_group_permission_id) REFERENCES locations_locationgrouppermission(id),
    ADD CONSTRAINT fk_elp_granted_by FOREIGN KEY (granted_by_id) REFERENCES accounts_user(id);

ALTER TABLE attendance_punchrecord
    ADD CONSTRAINT fk_punchrecord_employee FOREIGN KEY (employee_id) REFERENCES employees_employee(id),
    ADD CONSTRAINT fk_punchrecord_location FOREIGN KEY (location_id) REFERENCES locations_location(id),
    ADD CONSTRAINT fk_punchrecord_reviewed_by FOREIGN KEY (reviewed_by_id) REFERENCES accounts_user(id);

ALTER TABLE attendance_devicebinding
    ADD CONSTRAINT fk_devicebinding_employee FOREIGN KEY (employee_id) REFERENCES employees_employee(id),
    ADD CONSTRAINT fk_devicebinding_unbound_by FOREIGN KEY (unbound_by_id) REFERENCES accounts_user(id);

ALTER TABLE attendance_punchcorrectionrequest
    ADD CONSTRAINT fk_correction_employee FOREIGN KEY (employee_id) REFERENCES employees_employee(id),
    ADD CONSTRAINT fk_correction_location FOREIGN KEY (location_id) REFERENCES locations_location(id),
    ADD CONSTRAINT fk_correction_target_punch FOREIGN KEY (target_punch_record_id) REFERENCES attendance_punchrecord(id);

ALTER TABLE approvals_approvalflow
    ADD CONSTRAINT fk_approvalflow_submitted_by FOREIGN KEY (submitted_by_id) REFERENCES accounts_user(id),
    ADD CONSTRAINT fk_approvalflow_leave_request FOREIGN KEY (leave_request_id) REFERENCES leave_leaverequest(id),
    ADD CONSTRAINT fk_approvalflow_overtime_request FOREIGN KEY (overtime_request_id) REFERENCES leave_overtimerequest(id),
    ADD CONSTRAINT fk_approvalflow_correction_request FOREIGN KEY (punch_correction_request_id) REFERENCES attendance_punchcorrectionrequest(id);

ALTER TABLE approvals_approvalstep
    ADD CONSTRAINT fk_approvalstep_flow FOREIGN KEY (approval_flow_id) REFERENCES approvals_approvalflow(id) ON DELETE CASCADE,
    ADD CONSTRAINT fk_approvalstep_approver FOREIGN KEY (approver_id) REFERENCES accounts_user(id),
    ADD CONSTRAINT fk_approvalstep_delegated_from FOREIGN KEY (delegated_from_id) REFERENCES accounts_user(id);

ALTER TABLE approvals_approverdelegation
    ADD CONSTRAINT fk_delegation_delegator FOREIGN KEY (delegator_id) REFERENCES accounts_user(id),
    ADD CONSTRAINT fk_delegation_delegate FOREIGN KEY (delegate_id) REFERENCES accounts_user(id);

ALTER TABLE leave_leavebalance
    ADD CONSTRAINT fk_leavebalance_employee FOREIGN KEY (employee_id) REFERENCES employees_employee(id),
    ADD CONSTRAINT fk_leavebalance_type FOREIGN KEY (leave_type_id) REFERENCES leave_leavetype(id);

ALTER TABLE leave_leaverequest
    ADD CONSTRAINT fk_leaverequest_employee FOREIGN KEY (employee_id) REFERENCES employees_employee(id),
    ADD CONSTRAINT fk_leaverequest_type FOREIGN KEY (leave_type_id) REFERENCES leave_leavetype(id);

ALTER TABLE leave_overtimerequest
    ADD CONSTRAINT fk_overtimerequest_employee FOREIGN KEY (employee_id) REFERENCES employees_employee(id);

ALTER TABLE compliance_holiday
    ADD CONSTRAINT fk_holiday_legal_entity FOREIGN KEY (legal_entity_id) REFERENCES organizations_legalentity(id);

ALTER TABLE compliance_datasubjectrequest
    ADD CONSTRAINT fk_dsr_employee FOREIGN KEY (employee_id) REFERENCES employees_employee(id),
    ADD CONSTRAINT fk_dsr_resolved_by FOREIGN KEY (resolved_by_id) REFERENCES accounts_user(id);

ALTER TABLE audit_auditlog
    ADD CONSTRAINT fk_auditlog_actor FOREIGN KEY (actor_id) REFERENCES accounts_user(id);

-- ============================================================================
-- Indexes
-- ============================================================================

CREATE INDEX idx_roleassignment_user ON accounts_roleassignment (user_id);
CREATE INDEX idx_roleassignment_legal_entity ON accounts_roleassignment (legal_entity_id);
CREATE INDEX idx_roleassignment_department ON accounts_roleassignment (department_id);

CREATE INDEX idx_employee_department ON employees_employee (department_id);
CREATE INDEX idx_employee_employment_status ON employees_employee (employment_status);
CREATE INDEX idx_employee_legal_entity ON employees_employee (legal_entity_id);
CREATE INDEX idx_employee_manager ON employees_employee (manager_id);

CREATE INDEX idx_department_legal_entity ON organizations_department (legal_entity_id);
CREATE INDEX idx_department_parent ON organizations_department (parent_id);

CREATE INDEX idx_location_point ON locations_location USING gist (point);
CREATE INDEX idx_location_fence_polygon ON locations_location USING gist (fence_polygon);
CREATE INDEX idx_location_legal_entity ON locations_location (legal_entity_id);

CREATE INDEX idx_elp_employee_location ON locations_employeelocationpermission (employee_id, location_id);

CREATE INDEX idx_punchrecord_employee_timestamp ON attendance_punchrecord (employee_id, "timestamp");
CREATE INDEX idx_punchrecord_point ON attendance_punchrecord USING gist (point);
CREATE INDEX idx_punchrecord_is_anomaly ON attendance_punchrecord (is_anomaly);
CREATE INDEX idx_punchrecord_is_reviewed ON attendance_punchrecord (is_reviewed);

-- Only one ACTIVE binding per (employee, device) at a time; the DB-level guard the
-- advisory-lock-protected bind flow (Phase B4) relies on as the final backstop.
CREATE UNIQUE INDEX uq_devicebinding_active_device
    ON attendance_devicebinding (employee_id, device_id) WHERE is_active;

CREATE INDEX idx_correction_employee_status ON attendance_punchcorrectionrequest (employee_id, status);

CREATE INDEX idx_leaverequest_employee_status ON leave_leaverequest (employee_id, status);
CREATE INDEX idx_overtimerequest_employee_status ON leave_overtimerequest (employee_id, status);
CREATE INDEX idx_dsr_employee_status ON compliance_datasubjectrequest (employee_id, status);

CREATE INDEX idx_auditlog_target ON audit_auditlog (target_type, target_id);
CREATE INDEX idx_auditlog_timestamp ON audit_auditlog ("timestamp");
