package com.manpower.reports.service;

import java.time.Duration;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Redis-backed fixed-window limiter, scoped narrowly to the CSV-export branch of the
 * three report endpoints only -- JSON browsing is unthrottled, matching the Django
 * project's deliberately narrow ScopedRateThrottle usage (a compromised manager
 * account bulk-exporting many employees' data at once is the risk being guarded
 * against, not ordinary report viewing). django-axes' equivalent concern for login is
 * covered separately by accounts.LoginAttemptService.
 */
@Service
public class DataExportRateLimiter {

    private static final int LIMIT_PER_HOUR = 20;

    private final StringRedisTemplate redisTemplate;

    public DataExportRateLimiter(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void checkAndRecord(UUID actorId) {
        String key = "data-export-rate:" + actorId;
        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redisTemplate.expire(key, Duration.ofHours(1));
        }
        if (count != null && count > LIMIT_PER_HOUR) {
            throw new DataExportRateLimitExceededException("匯出次數已達每小時上限，請稍後再試。");
        }
    }
}
