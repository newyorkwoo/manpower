package com.manpower.attendance.repository;

import com.manpower.attendance.entity.DeviceBinding;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeviceBindingRepository extends JpaRepository<DeviceBinding, UUID> {

    Optional<DeviceBinding> findByEmployeeIdAndDeviceIdAndActiveTrue(UUID employeeId, String deviceId);

    long countByEmployeeIdAndActiveTrue(UUID employeeId);
}
