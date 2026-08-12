"""寫入端：打卡送出流程與補打卡核准邏輯。

過去 PunchView.post() 直接內嵌全部 5 項異常判斷（未授權地點、圍籬外、GPS 精度
不足、裝置未綁定、時鐘漂移、跨地點打卡），anomalies.py 只抽出其中 2 項；
這裡把全部 5 項統一收斂成一個函式，view 只負責處理 HTTP 請求/回應。
"""

from __future__ import annotations

from django.utils import timezone

from apps.attendance.anomalies import has_clock_drift, has_cross_location_punch_today
from apps.attendance.devices import resolve_device_binding
from apps.attendance.models import (
    AnomalyReason,
    CorrectionAction,
    PunchCorrectionRequestStatus,
    PunchRecord,
    PunchSource,
)
from apps.audit.models import ActionType
from apps.common.audit import record_audit_event
from apps.locations.geofencing import check_punch_eligibility

LOW_GPS_ACCURACY_THRESHOLD_METERS = 100


class MockLocationDetected(Exception):
    """偵測到模擬定位——打卡流程中唯一真正拒絕建立紀錄的情況
    （見 PunchRecord docstring：其餘異常一律標記留存，不拒絕，符合勞基法第 30 條）。"""


def evaluate_punch_anomalies(*, employee, location, point, accuracy_meters, device_id, device_timestamp, as_of=None):
    """回傳 (anomaly_reasons, eligibility)。"""
    as_of = as_of or timezone.now()
    eligibility = check_punch_eligibility(employee, location, point, as_of=as_of)
    is_recognized_device, _ = resolve_device_binding(employee, device_id)

    anomaly_reasons = []
    if not eligibility.is_authorized_location:
        anomaly_reasons.append(AnomalyReason.UNAUTHORIZED_LOCATION)
    if not eligibility.is_within_fence:
        anomaly_reasons.append(AnomalyReason.OUT_OF_FENCE)
    if accuracy_meters is not None and accuracy_meters > LOW_GPS_ACCURACY_THRESHOLD_METERS:
        anomaly_reasons.append(AnomalyReason.LOW_GPS_ACCURACY)
    if not is_recognized_device:
        anomaly_reasons.append(AnomalyReason.UNRECOGNIZED_DEVICE)
    if has_clock_drift(device_timestamp, as_of=as_of):
        anomaly_reasons.append(AnomalyReason.CLOCK_DRIFT)
    if has_cross_location_punch_today(employee, location, as_of=as_of):
        anomaly_reasons.append(AnomalyReason.CROSS_LOCATION)

    return anomaly_reasons, eligibility


def submit_punch(*, employee, actor, data, request=None):
    """打卡送出的完整流程。模擬定位一律拒絕建立紀錄（只留 AuditLog，
    raise MockLocationDetected 讓 view 轉成 400）；其餘情況一律建立
    PunchRecord，異常只標記、不阻擋。"""
    location = data["location"]
    point = data["point"]

    if data.get("is_mock_location"):
        record_audit_event(
            actor=actor,
            action=ActionType.MOCK_LOCATION_DETECTED,
            target=employee,
            after={"device_id": data["device_id"], "location_id": str(location.id)},
            reason="偵測到模擬定位，打卡請求已拒絕。",
            request=request,
        )
        raise MockLocationDetected

    anomaly_reasons, eligibility = evaluate_punch_anomalies(
        employee=employee,
        location=location,
        point=point,
        accuracy_meters=data.get("accuracy_meters"),
        device_id=data["device_id"],
        device_timestamp=data.get("device_timestamp"),
    )

    return PunchRecord.objects.create(
        employee=employee,
        location=location,
        punch_type=data["punch_type"],
        point=point,
        gps_accuracy_meters=data.get("accuracy_meters"),
        device_id=data["device_id"],
        device_timestamp=data.get("device_timestamp"),
        is_within_fence=eligibility.is_within_fence,
        is_authorized_location=eligibility.is_authorized_location,
        anomaly_reasons=anomaly_reasons,
        is_anomaly=bool(anomaly_reasons),
    )


def review_punch_anomaly(*, record, actor, note, request=None):
    record.is_reviewed = True
    record.reviewed_by = actor
    record.reviewed_at = timezone.now()
    record.review_note = note
    record.save(update_fields=["is_reviewed", "reviewed_by", "reviewed_at", "review_note"])

    record_audit_event(
        actor=actor,
        action=ActionType.ANOMALY_REVIEWED,
        target=record,
        after={"anomaly_reasons": record.anomaly_reasons, "note": note},
        reason=note,
        request=request,
    )
    return record


def apply_correction(*, correction, actor=None, request=None):
    """補打卡核准後的實際異動：搬自過去 PunchCorrectionRequest.on_approved 的
    model 方法內容，行為完全不變，只是稽核紀錄改走共用的 record_audit_event
    入口（過去是直接呼叫 AuditLog.objects.create()）。"""
    if correction.action == CorrectionAction.ADD:
        old_value = None
        record = PunchRecord.objects.create(
            employee=correction.employee,
            location=correction.location,
            punch_type=correction.punch_type,
            point=correction.location.point,
            is_within_fence=True,
            is_authorized_location=True,
            effective_timestamp=correction.corrected_timestamp,
            source=PunchSource.MANUAL_CORRECTION,
            device_id="MANUAL_CORRECTION",
        )
        new_value = {
            "punch_record_id": str(record.id),
            "punch_type": record.punch_type,
            "effective_timestamp": correction.corrected_timestamp.isoformat(),
            "location": correction.location.code,
        }
    else:
        record = correction.target_punch_record
        old_value = {"effective_timestamp": record.effective_at.isoformat()}
        record.effective_timestamp = correction.corrected_timestamp
        record.source = PunchSource.MANUAL_CORRECTION
        record.save(update_fields=["effective_timestamp", "source"])
        new_value = {"effective_timestamp": correction.corrected_timestamp.isoformat()}

    correction.status = PunchCorrectionRequestStatus.APPROVED
    correction.save(update_fields=["status"])

    record_audit_event(
        actor=actor,
        action=ActionType.MANUAL_PUNCH_CORRECTION,
        target=record,
        before=old_value,
        after=new_value,
        reason=correction.reason,
        request=request,
    )
    return record
