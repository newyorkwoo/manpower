-- Adds created_by_id/updated_by_id to every table backed by TimestampedEntity, so
-- every row (not just the ~11 operations common.audit.AuditService already covers)
-- records who created/last touched it, alongside the created_at/updated_at that were
-- already there. No FK to accounts_user, matching TimestampedEntity's own javadoc: a
-- FK here would be safe today (users are deactivated, never hard-deleted), but a plain
-- UUID keeps this base class's schema free of ties to a specific module.

ALTER TABLE accounts_user ADD COLUMN created_by_id uuid;
ALTER TABLE accounts_user ADD COLUMN updated_by_id uuid;

ALTER TABLE accounts_roleassignment ADD COLUMN created_by_id uuid;
ALTER TABLE accounts_roleassignment ADD COLUMN updated_by_id uuid;

ALTER TABLE organizations_legalentity ADD COLUMN created_by_id uuid;
ALTER TABLE organizations_legalentity ADD COLUMN updated_by_id uuid;

ALTER TABLE organizations_department ADD COLUMN created_by_id uuid;
ALTER TABLE organizations_department ADD COLUMN updated_by_id uuid;

ALTER TABLE organizations_jobgroup ADD COLUMN created_by_id uuid;
ALTER TABLE organizations_jobgroup ADD COLUMN updated_by_id uuid;

ALTER TABLE employees_employee ADD COLUMN created_by_id uuid;
ALTER TABLE employees_employee ADD COLUMN updated_by_id uuid;

ALTER TABLE locations_location ADD COLUMN created_by_id uuid;
ALTER TABLE locations_location ADD COLUMN updated_by_id uuid;

ALTER TABLE locations_employeelocationpermission ADD COLUMN created_by_id uuid;
ALTER TABLE locations_employeelocationpermission ADD COLUMN updated_by_id uuid;

ALTER TABLE locations_locationgrouppermission ADD COLUMN created_by_id uuid;
ALTER TABLE locations_locationgrouppermission ADD COLUMN updated_by_id uuid;

ALTER TABLE attendance_devicebinding ADD COLUMN created_by_id uuid;
ALTER TABLE attendance_devicebinding ADD COLUMN updated_by_id uuid;

ALTER TABLE attendance_punchrecord ADD COLUMN created_by_id uuid;
ALTER TABLE attendance_punchrecord ADD COLUMN updated_by_id uuid;

ALTER TABLE attendance_punchcorrectionrequest ADD COLUMN created_by_id uuid;
ALTER TABLE attendance_punchcorrectionrequest ADD COLUMN updated_by_id uuid;

ALTER TABLE leave_leavetype ADD COLUMN created_by_id uuid;
ALTER TABLE leave_leavetype ADD COLUMN updated_by_id uuid;

ALTER TABLE leave_leavebalance ADD COLUMN created_by_id uuid;
ALTER TABLE leave_leavebalance ADD COLUMN updated_by_id uuid;

ALTER TABLE leave_leaverequest ADD COLUMN created_by_id uuid;
ALTER TABLE leave_leaverequest ADD COLUMN updated_by_id uuid;

ALTER TABLE leave_overtimerequest ADD COLUMN created_by_id uuid;
ALTER TABLE leave_overtimerequest ADD COLUMN updated_by_id uuid;

ALTER TABLE approvals_approvalflow ADD COLUMN created_by_id uuid;
ALTER TABLE approvals_approvalflow ADD COLUMN updated_by_id uuid;

ALTER TABLE approvals_approvalstep ADD COLUMN created_by_id uuid;
ALTER TABLE approvals_approvalstep ADD COLUMN updated_by_id uuid;

ALTER TABLE approvals_approverdelegation ADD COLUMN created_by_id uuid;
ALTER TABLE approvals_approverdelegation ADD COLUMN updated_by_id uuid;

ALTER TABLE compliance_holiday ADD COLUMN created_by_id uuid;
ALTER TABLE compliance_holiday ADD COLUMN updated_by_id uuid;

ALTER TABLE compliance_datasubjectrequest ADD COLUMN created_by_id uuid;
ALTER TABLE compliance_datasubjectrequest ADD COLUMN updated_by_id uuid;
