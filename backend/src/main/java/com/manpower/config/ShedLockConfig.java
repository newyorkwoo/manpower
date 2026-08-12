package com.manpower.config;

import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.redis.spring.RedisLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;

/**
 * Guards the nightly scheduled jobs against double-execution when the backend runs as
 * multiple horizontally-scaled replicas (the whole point of designing for punch-time
 * concurrency implies the app can scale out) -- without this, every replica would fire
 * its own copy of each @Scheduled job. Redis-backed since Redis is already in the
 * stack (also used for the authorized-locations cache and login lockout).
 */
@Configuration
@EnableSchedulerLock(defaultLockAtMostFor = "PT30M")
public class ShedLockConfig {

    @Bean
    public LockProvider lockProvider(RedisConnectionFactory connectionFactory) {
        return new RedisLockProvider(connectionFactory, "manpower");
    }
}
