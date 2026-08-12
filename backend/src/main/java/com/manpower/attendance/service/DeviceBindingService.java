package com.manpower.attendance.service;

import com.manpower.attendance.entity.DeviceBinding;
import com.manpower.attendance.repository.DeviceBindingRepository;
import com.manpower.employees.entity.Employee;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DeviceBindingService {

    public static final int MAX_ACTIVE_DEVICES_PER_EMPLOYEE = 2;

    private final DeviceBindingRepository deviceBindingRepository;
    private final EntityManager entityManager;

    public DeviceBindingService(DeviceBindingRepository deviceBindingRepository, EntityManager entityManager) {
        this.deviceBindingRepository = deviceBindingRepository;
        this.entityManager = entityManager;
    }

    /**
     * Returns whether the device is recognized (already bound, or newly auto-bound
     * because the employee is under the cap). An unrecognized device does NOT block
     * the punch -- it's flagged UNRECOGNIZED_DEVICE and an admin unbinds an old device
     * to make room (Phase F7 admin section).
     *
     * The Django project's version does check-count-then-create with no locking --
     * two concurrent punches from new devices can both read "count < 2" before either
     * commits, exceeding the cap. This wraps the check+bind in a Postgres advisory
     * lock scoped to the employee id, held only for the transaction's duration
     * (auto-released at commit/rollback, no manual cleanup needed): concurrent binds
     * for DIFFERENT employees never contend, only concurrent binds for the SAME
     * employee serialize -- exactly the scope this needs to stay safe under a
     * shift-change punch burst without serializing unrelated employees' requests.
     */
    @Transactional
    public boolean resolveDeviceBinding(Employee employee, String deviceId) {
        if (deviceBindingRepository.findByEmployeeIdAndDeviceIdAndActiveTrue(employee.getId(), deviceId).isPresent()) {
            return true;
        }

        lockEmployeeForDeviceBinding(employee.getId());

        // Re-check after acquiring the lock: a concurrent request for this same
        // employee may have just bound a device while this one was waiting.
        if (deviceBindingRepository.findByEmployeeIdAndDeviceIdAndActiveTrue(employee.getId(), deviceId).isPresent()) {
            return true;
        }

        long activeCount = deviceBindingRepository.countByEmployeeIdAndActiveTrue(employee.getId());
        if (activeCount < MAX_ACTIVE_DEVICES_PER_EMPLOYEE) {
            deviceBindingRepository.save(new DeviceBinding(employee, deviceId));
            return true;
        }
        return false;
    }

    private void lockEmployeeForDeviceBinding(java.util.UUID employeeId) {
        entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(hashtext(CAST(:employeeId AS text)))")
                .setParameter("employeeId", employeeId.toString())
                .getSingleResult();
    }
}
