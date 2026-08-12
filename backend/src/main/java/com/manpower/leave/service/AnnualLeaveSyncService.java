package com.manpower.leave.service;

import com.manpower.compliance.service.LeaveAccrualCalculator;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.entity.EmploymentStatus;
import com.manpower.employees.repository.EmployeeRepository;
import com.manpower.leave.entity.LeaveBalance;
import com.manpower.leave.entity.LeaveType;
import com.manpower.leave.repository.LeaveBalanceRepository;
import com.manpower.leave.repository.LeaveTypeRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnnualLeaveSyncService {

    public static final String ANNUAL_LEAVE_TYPE_CODE = "ANNUAL";

    private final LeaveTypeRepository leaveTypeRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final EmployeeRepository employeeRepository;

    public AnnualLeaveSyncService(
            LeaveTypeRepository leaveTypeRepository,
            LeaveBalanceRepository leaveBalanceRepository,
            EmployeeRepository employeeRepository) {
        this.leaveTypeRepository = leaveTypeRepository;
        this.leaveBalanceRepository = leaveBalanceRepository;
        this.employeeRepository = employeeRepository;
    }

    /** Idempotent: only backfills missing periods, never overwrites an existing (possibly manually-adjusted) record. */
    @Transactional
    public List<LeaveBalance> syncAnnualLeaveBalances(Employee employee, LocalDate asOf) {
        LeaveType leaveType = leaveTypeRepository.findByCode(ANNUAL_LEAVE_TYPE_CODE)
                .orElseThrow(() -> new AnnualLeaveTypeNotConfiguredException(
                        "找不到代碼為 " + ANNUAL_LEAVE_TYPE_CODE + " 的假別，請先於假別主檔建立特休假別。"));

        List<LeaveBalance> created = new ArrayList<>();
        for (var period : LeaveAccrualCalculator.annualLeavePeriods(employee.getHireDate(), asOf)) {
            var existing = leaveBalanceRepository.findByEmployeeIdAndLeaveTypeIdAndPeriodStart(
                    employee.getId(), leaveType.getId(), period.start());
            if (existing.isEmpty()) {
                LeaveBalance balance = leaveBalanceRepository.save(
                        new LeaveBalance(employee, leaveType, period.start(), period.end(), period.days()));
                created.add(balance);
            }
        }
        return created;
    }

    @Transactional
    public int syncAnnualLeaveBalancesForAllActiveEmployees() {
        int totalCreated = 0;
        for (Employee employee : employeeRepository.findByEmploymentStatus(EmploymentStatus.ACTIVE)) {
            totalCreated += syncAnnualLeaveBalances(employee, LocalDate.now()).size();
        }
        return totalCreated;
    }
}
