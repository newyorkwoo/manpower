package com.manpower.accounts.service;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Redis-backed login lockout (5 failures / 30 min, keyed on employeeNo+IP) -- replaces
 * django-axes. Redis rather than in-process state because the lockout must be shared
 * across however many backend replicas are running, not per-instance.
 */
@Service
public class LoginAttemptService {

    private final StringRedisTemplate redisTemplate;
    private final int failureLimit;
    private final Duration cooloff;

    public LoginAttemptService(
            StringRedisTemplate redisTemplate,
            @Value("${manpower.security.login-lockout.failure-limit}") int failureLimit,
            @Value("${manpower.security.login-lockout.cooloff-minutes}") long cooloffMinutes) {
        this.redisTemplate = redisTemplate;
        this.failureLimit = failureLimit;
        this.cooloff = Duration.ofMinutes(cooloffMinutes);
    }

    public boolean isLocked(String employeeNo, String ipAddress) {
        String value = redisTemplate.opsForValue().get(key(employeeNo, ipAddress));
        return value != null && Integer.parseInt(value) >= failureLimit;
    }

    public void recordFailure(String employeeNo, String ipAddress) {
        String redisKey = key(employeeNo, ipAddress);
        Long count = redisTemplate.opsForValue().increment(redisKey);
        if (count != null && count == 1L) {
            redisTemplate.expire(redisKey, cooloff);
        }
    }

    public void recordSuccess(String employeeNo, String ipAddress) {
        redisTemplate.delete(key(employeeNo, ipAddress));
    }

    private String key(String employeeNo, String ipAddress) {
        return "login-attempts:" + employeeNo + ":" + ipAddress;
    }
}
