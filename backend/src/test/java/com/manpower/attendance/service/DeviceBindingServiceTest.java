package com.manpower.attendance.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.manpower.AbstractIntegrationTest;
import com.manpower.attendance.repository.DeviceBindingRepository;
import com.manpower.employees.dto.EmployeeCreateRequest;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.service.EmployeeService;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.DepartmentRepository;
import com.manpower.organizations.repository.LegalEntityRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Verifies the fix for the race condition the plan called out explicitly: the Django
 * project's check-count-then-create had no locking, so concurrent binds for the same
 * employee could both read "count < 2" before either committed. This test fires several
 * concurrent bind attempts for brand-new devices under the SAME employee and asserts
 * the cap is never exceeded -- if the advisory lock weren't working, this test would be
 * flaky (fails occasionally under real thread interleaving), not reliably red.
 */
class DeviceBindingServiceTest extends AbstractIntegrationTest {

    @Autowired
    private DeviceBindingService deviceBindingService;
    @Autowired
    private DeviceBindingRepository deviceBindingRepository;
    @Autowired
    private EmployeeService employeeService;
    @Autowired
    private LegalEntityRepository legalEntityRepository;
    @Autowired
    private DepartmentRepository departmentRepository;
    @Autowired
    private PlatformTransactionManager transactionManager;

    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void setUpTransactionTemplate() {
        transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Test
    void concurrentBindAttemptsForTheSameEmployeeNeverExceedTheCap() throws InterruptedException {
        Employee employee = transactionTemplate.execute(status -> seedEmployee());

        int attemptCount = 6;
        ExecutorService pool = Executors.newFixedThreadPool(attemptCount);
        CountDownLatch ready = new CountDownLatch(attemptCount);
        CountDownLatch go = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(attemptCount);
        AtomicInteger recognizedCount = new AtomicInteger();

        for (int i = 0; i < attemptCount; i++) {
            String deviceId = "CONCURRENT-DEVICE-" + i;
            pool.submit(() -> {
                ready.countDown();
                try {
                    go.await();
                    Boolean recognized = transactionTemplate.execute(
                            status -> deviceBindingService.resolveDeviceBinding(employee, deviceId));
                    if (Boolean.TRUE.equals(recognized)) {
                        recognizedCount.incrementAndGet();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }

        ready.await(5, TimeUnit.SECONDS);
        go.countDown();
        done.await(10, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(recognizedCount.get()).isEqualTo(DeviceBindingService.MAX_ACTIVE_DEVICES_PER_EMPLOYEE);
        assertThat(deviceBindingRepository.countByEmployeeIdAndActiveTrue(employee.getId()))
                .isEqualTo(DeviceBindingService.MAX_ACTIVE_DEVICES_PER_EMPLOYEE);
    }

    @Test
    void aDeviceAlreadyBoundIsRecognizedWithoutCreatingADuplicateBinding() {
        Employee employee = transactionTemplate.execute(status -> seedEmployee());
        transactionTemplate.executeWithoutResult(
                status -> deviceBindingService.resolveDeviceBinding(employee, "REPEAT-DEVICE"));

        boolean recognizedAgain = Boolean.TRUE.equals(transactionTemplate.execute(
                status -> deviceBindingService.resolveDeviceBinding(employee, "REPEAT-DEVICE")));

        assertThat(recognizedAgain).isTrue();
        assertThat(deviceBindingRepository.countByEmployeeIdAndActiveTrue(employee.getId())).isEqualTo(1);
    }

    private Employee seedEmployee() {
        LegalEntity le = legalEntityRepository.save(new LegalEntity("DEV-LE-" + System.nanoTime() % 100000, "Dev Co", "12345678"));
        Department dept = departmentRepository.save(new Department(le, "DEV-D-" + System.nanoTime() % 100000, "Dept"));
        return employeeService.create(new EmployeeCreateRequest(
                "DEV-E-" + System.nanoTime(), "Device Test Employee",
                "A" + (100000000 + (System.nanoTime() % 900000000)),
                le.getId(), dept.getId(), null, null, LocalDate.of(2020, 1, 1)));
    }
}
