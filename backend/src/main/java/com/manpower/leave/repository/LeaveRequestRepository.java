package com.manpower.leave.repository;

import com.manpower.leave.entity.LeaveRequest;
import com.manpower.leave.entity.LeaveRequestStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, UUID>, JpaSpecificationExecutor<LeaveRequest> {

    /** Requests overlapping [monthStart, monthEnd] at all -- the caller intersects each one against the month boundaries itself (see ReportService, the cross-month fix). */
    @Query("""
            SELECT r FROM LeaveRequest r
            WHERE r.employee.id IN :employeeIds AND r.status = :status
              AND r.startDate <= :monthEnd AND r.endDate >= :monthStart
            """)
    List<LeaveRequest> findApprovedOverlapping(
            @Param("employeeIds") List<UUID> employeeIds,
            @Param("status") LeaveRequestStatus status,
            @Param("monthStart") LocalDate monthStart,
            @Param("monthEnd") LocalDate monthEnd);
}
