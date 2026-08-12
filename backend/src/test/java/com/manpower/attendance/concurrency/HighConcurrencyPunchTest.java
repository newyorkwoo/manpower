package com.manpower.attendance.concurrency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.manpower.AbstractIntegrationTest;
import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.attendance.repository.PunchRecordRepository;
import com.manpower.common.security.JwtService;
import com.manpower.employees.dto.EmployeeCreateRequest;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.repository.EmployeeRepository;
import com.manpower.employees.service.EmployeeService;
import com.manpower.locations.entity.EmployeeLocationPermission;
import com.manpower.locations.entity.GrantType;
import com.manpower.locations.entity.Location;
import com.manpower.locations.entity.PermissionSource;
import com.manpower.locations.geo.GeoPoints;
import com.manpower.locations.repository.EmployeeLocationPermissionRepository;
import com.manpower.locations.repository.LocationRepository;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.DepartmentRepository;
import com.manpower.organizations.repository.LegalEntityRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The concrete proof for this rewrite's stated goal: 100+ employees punching in during
 * the same shift-change window. 150 distinct employees, each with their own account,
 * device, and location grant, fire POST /api/punch AT THE SAME INSTANT (a
 * CountDownLatch barrier releases every thread together, not staggered), through the
 * REAL HTTP dispatch/security-filter/transaction stack against the Testcontainers
 * Postgres+Redis instance -- not a mocked-out unit test. Reports p95/max latency as
 * the plan called for, not just a pass/fail assertion, so the concurrency work has a
 * number attached to it.
 *
 * Not @Transactional: 150 real concurrent HTTP-level punches need 150 real concurrent
 * transactions/connections, which a single shared test transaction would defeat
 * entirely (same reasoning as DeviceBindingServiceTest and RetentionPurgeServiceTest).
 */
class HighConcurrencyPunchTest extends AbstractIntegrationTest {

    private static final int EMPLOYEE_COUNT = 150;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private tools.jackson.databind.ObjectMapper objectMapper;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private EmployeeService employeeService;
    @Autowired
    private EmployeeRepository employeeRepository;
    @Autowired
    private LegalEntityRepository legalEntityRepository;
    @Autowired
    private DepartmentRepository departmentRepository;
    @Autowired
    private LocationRepository locationRepository;
    @Autowired
    private EmployeeLocationPermissionRepository employeeLocationPermissionRepository;
    @Autowired
    private PunchRecordRepository punchRecordRepository;

    @Test
    void oneHundredFiftyEmployeesPunchingAtTheSameInstantAllSucceed() throws Exception {
        LegalEntity legalEntity = legalEntityRepository.save(new LegalEntity("LOAD-LE", "Load Test Co", "12345678"));
        Department department = departmentRepository.save(new Department(legalEntity, "LOAD-D", "Load Dept"));
        Location location = locationRepository.save(Location.circleFence(
                legalEntity, "LOAD-LOC", "Shift Change Site", GeoPoints.of(121.5645, 25.0330), 100));

        record Actor(String token, com.manpower.attendance.dto.PunchRequest request) {
        }

        List<Actor> actors = new ArrayList<>(EMPLOYEE_COUNT);
        for (int i = 0; i < EMPLOYEE_COUNT; i++) {
            User user = userRepository.save(new User("LOAD-USER-" + i, passwordEncoder.encode("x")));
            Employee employee = employeeService.create(new EmployeeCreateRequest(
                    "LOAD-EMP-" + i, "Load Employee " + i, "A" + String.format("%09d", i),
                    legalEntity.getId(), department.getId(), null, null, LocalDate.of(2022, 1, 1)));
            employee.setUser(user);
            employeeRepository.save(employee);
            employeeLocationPermissionRepository.save(new EmployeeLocationPermission(
                    employee, location, PermissionSource.INDIVIDUAL, GrantType.GRANT));

            String token = jwtService.issueAccessToken(user.getId(), List.of("EMPLOYEE"));
            var request = new com.manpower.attendance.dto.PunchRequest(
                    location.getId(), com.manpower.attendance.entity.PunchType.CLOCK_IN,
                    GeoPoints.of(121.5646, 25.0331), 10.0, "LOAD-DEVICE-" + i, null, false);
            actors.add(new Actor(token, request));
        }

        // One thread per employee, not a smaller capped pool: the whole point is every
        // punch arriving at the same instant, which needs every task actually running
        // (not queued behind an undersized pool) when the barrier releases. Real
        // concurrency pressure still shows up downstream, at HikariCP's much smaller
        // connection pool (20, see application.yml) -- exactly what this test verifies
        // holds up under queuing rather than failing.
        ExecutorService pool = Executors.newFixedThreadPool(EMPLOYEE_COUNT);
        CountDownLatch ready = new CountDownLatch(EMPLOYEE_COUNT);
        CountDownLatch go = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(EMPLOYEE_COUNT);
        AtomicInteger successCount = new AtomicInteger();
        List<Long> latenciesMs = new CopyOnWriteArrayList<>();
        List<Throwable> failures = new CopyOnWriteArrayList<>();

        for (Actor actor : actors) {
            pool.submit(() -> {
                ready.countDown();
                try {
                    go.await();
                    Instant start = Instant.now();
                    var result = mockMvc.perform(post("/api/punch")
                                    .header("Authorization", "Bearer " + actor.token())
                                    .contentType("application/json")
                                    .content(objectMapper.writeValueAsString(actor.request())))
                            .andReturn();
                    long elapsedMs = Duration.between(start, Instant.now()).toMillis();
                    latenciesMs.add(elapsedMs);
                    if (result.getResponse().getStatus() == 201) {
                        successCount.incrementAndGet();
                    } else {
                        failures.add(new AssertionError(
                                "Unexpected status " + result.getResponse().getStatus() + ": "
                                        + result.getResponse().getContentAsString()));
                    }
                } catch (Throwable t) {
                    failures.add(t);
                } finally {
                    done.countDown();
                }
            });
        }

        boolean allReady = ready.await(10, TimeUnit.SECONDS);
        go.countDown();
        boolean allDone = done.await(60, TimeUnit.SECONDS);
        pool.shutdown();

        System.out.printf(
                "High-concurrency punch test: %d employees, %d succeeded, %d failed%n",
                EMPLOYEE_COUNT, successCount.get(), failures.size());
        failures.forEach(Throwable::printStackTrace);

        if (!latenciesMs.isEmpty()) {
            var sortedLatencies = latenciesMs.stream().sorted().toList();
            int p95Index = Math.max(0, (int) (sortedLatencies.size() * 0.95) - 1);
            System.out.printf(
                    "p95=%dms, max=%dms%n", sortedLatencies.get(p95Index), sortedLatencies.get(sortedLatencies.size() - 1));
        }

        assertThat(allReady).isTrue();
        assertThat(allDone).isTrue();
        assertThat(failures).isEmpty();
        assertThat(successCount.get()).isEqualTo(EMPLOYEE_COUNT);
        assertThat(punchRecordRepository.count()).isGreaterThanOrEqualTo(EMPLOYEE_COUNT);
    }
}
