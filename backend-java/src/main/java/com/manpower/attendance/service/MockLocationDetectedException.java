package com.manpower.attendance.service;

/** The one anomaly that actually rejects the punch outright -- see PunchService.submitPunch. */
public class MockLocationDetectedException extends RuntimeException {

    public MockLocationDetectedException() {
        super("偵測到模擬定位，打卡已被拒絕並記錄。");
    }
}
