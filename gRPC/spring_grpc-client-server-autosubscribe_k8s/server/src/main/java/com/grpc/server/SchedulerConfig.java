package com.grpc.server;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@ConditionalOnProperty(
        prefix = "app.scheduler",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = false
)
public class SchedulerConfig {
}
