package com.manpower.common.scheduling;

import static org.assertj.core.api.Assertions.assertThat;

import com.manpower.AbstractIntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import net.javacrumbs.shedlock.core.DefaultLockingTaskExecutor;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Simulates two backend replicas racing to run the same scheduled job at the same
 * instant: two independent LockingTaskExecutor instances (standing in for two app
 * processes) share ONE LockProvider backed by the real Redis container, contend for
 * the identical lock name concurrently, and only one's task should actually execute --
 * the other must silently skip rather than double-run the job. This is what
 * ScheduledJobs' @SchedulerLock annotations rely on in production with multiple
 * horizontally-scaled replicas.
 */
class ShedLockConcurrencyTest extends AbstractIntegrationTest {

    @Autowired
    private LockProvider lockProvider;

    @Test
    void onlyOneOfTwoConcurrentReplicasActuallyRunsTheLockedTask() throws InterruptedException {
        var executorA = new DefaultLockingTaskExecutor(lockProvider);
        var executorB = new DefaultLockingTaskExecutor(lockProvider);
        AtomicInteger executionCount = new AtomicInteger();

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        Runnable task = () -> {
            executionCount.incrementAndGet();
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
        LockConfiguration lockConfig = new LockConfiguration(
                Instant.now(), "shedlock-concurrency-test", Duration.ofMinutes(1), Duration.ofSeconds(1));

        pool.submit(() -> {
            ready.countDown();
            awaitQuietly(go);
            executorA.executeWithLock(task, lockConfig);
            done.countDown();
        });
        pool.submit(() -> {
            ready.countDown();
            awaitQuietly(go);
            executorB.executeWithLock(task, lockConfig);
            done.countDown();
        });

        ready.await(5, TimeUnit.SECONDS);
        go.countDown();
        done.await(10, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(executionCount.get()).isEqualTo(1);
    }

    private void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
