package com.manpower.leave.repository;

import com.manpower.leave.entity.LeaveBalance;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LeaveBalanceRepository extends JpaRepository<LeaveBalance, UUID> {

    @Query("""
            SELECT b FROM LeaveBalance b
            WHERE b.employee.id = :employeeId AND b.leaveType.id = :leaveTypeId
              AND b.periodStart <= :asOf AND b.periodEnd >= :asOf
            """)
    Optional<LeaveBalance> findCurrent(
            @Param("employeeId") UUID employeeId, @Param("leaveTypeId") UUID leaveTypeId, @Param("asOf") LocalDate asOf);

    Optional<LeaveBalance> findByEmployeeIdAndLeaveTypeIdAndPeriodStart(UUID employeeId, UUID leaveTypeId, LocalDate periodStart);

    @Query("""
            SELECT b FROM LeaveBalance b
            WHERE b.employee.id IN :employeeIds AND b.periodStart <= :asOf AND b.periodEnd >= :asOf
            ORDER BY b.employee.employeeNo, b.leaveType.code
            """)
    List<LeaveBalance> findCurrentForEmployees(@Param("employeeIds") List<UUID> employeeIds, @Param("asOf") LocalDate asOf);

    List<LeaveBalance> findByEmployeeIdOrderByPeriodStartDesc(UUID employeeId);
}
