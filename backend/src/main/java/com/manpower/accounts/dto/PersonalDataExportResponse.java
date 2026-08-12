package com.manpower.accounts.dto;

import com.manpower.attendance.dto.PunchCorrectionResponse;
import com.manpower.attendance.dto.PunchResponse;
import com.manpower.employees.dto.EmployeeResponse;
import com.manpower.leave.dto.LeaveRequestResponse;
import com.manpower.leave.dto.OvertimeRequestResponse;
import java.time.OffsetDateTime;
import java.util.List;

/** 個資法第 3、11 條當事人自助複製權：本人在系統中主要個資的彙整快照。 */
public record PersonalDataExportResponse(
        OffsetDateTime exportedAt,
        EmployeeResponse employee,
        List<PunchResponse> punchRecords,
        List<PunchCorrectionResponse> punchCorrectionRequests,
        List<LeaveRequestResponse> leaveRequests,
        List<OvertimeRequestResponse> overtimeRequests) {
}
