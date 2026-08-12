package com.manpower.common.scheduling;

import com.manpower.common.service.RetentionPurgeService;
import com.manpower.leave.service.AnnualLeaveSyncService;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Both schedules are deliberately staggered off-peak and deliberately NOT anywhere
 * near the punch-time concurrency window this rewrite is designed around. Each method
 * is @SchedulerLock-guarded (see ShedLockConfig) so exactly one backend replica runs
 * it, however many are scaled out.
 */
@Component
public class ScheduledJobs {

    private final RetentionPurgeService retentionPurgeService;
    private final AnnualLeaveSyncService annualLeaveSyncService;

    public ScheduledJobs(RetentionPurgeService retentionPurgeService, AnnualLeaveSyncService annualLeaveSyncService) {
        this.retentionPurgeService = retentionPurgeService;
        this.annualLeaveSyncService = annualLeaveSyncService;
    }

    @Scheduled(cron = "0 0 3 * * *", zone = "Asia/Taipei")
    @SchedulerLock(name = "purge-expired-records", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void purgeExpiredRecordsNightly() {
        retentionPurgeService.purgeExpiredRecords(true);
    }

    @Scheduled(cron = "0 0 2 * * *", zone = "Asia/Taipei")
    @SchedulerLock(name = "sync-annual-leave-balances", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void syncAnnualLeaveBalancesNightly() {
        annualLeaveSyncService.syncAnnualLeaveBalancesForAllActiveEmployees();
    }
}
