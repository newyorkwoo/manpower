package com.manpower.leave.repository;

import com.manpower.leave.entity.OvertimeRequest;
import com.manpower.leave.entity.OvertimeRequestStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OvertimeRequestRepository extends JpaRepository<OvertimeRequest, UUID>, JpaSpecificationExecutor<OvertimeRequest> {

    @Query("""
            SELECT o.employee.id AS employeeId, SUM(o.hours) AS totalHours
            FROM OvertimeRequest o
            WHERE o.employee.id IN :employeeIds AND o.status = :status
              AND FUNCTION('date_part', 'year', o.date) = :year
              AND FUNCTION('date_part', 'month', o.date) = :month
            GROUP BY o.employee.id
            """)
    List<Object[]> monthlyOvertimeHours(
            @Param("employeeIds") List<UUID> employeeIds,
            @Param("status") OvertimeRequestStatus status,
            @Param("year") int year,
            @Param("month") int month);

    @Query("""
            SELECT o FROM OvertimeRequest o
            WHERE o.employee.id IN :employeeIds AND o.status = :status
              AND FUNCTION('date_part', 'year', o.date) = :year
              AND FUNCTION('date_part', 'month', o.date) = :month
            ORDER BY o.employee.employeeNo, o.date
            """)
    List<OvertimeRequest> monthlyApprovedForPayroll(
            @Param("employeeIds") List<UUID> employeeIds,
            @Param("status") OvertimeRequestStatus status,
            @Param("year") int year,
            @Param("month") int month);
}
