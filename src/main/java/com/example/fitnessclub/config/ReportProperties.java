package com.example.fitnessclub.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.report")
public record ReportProperties(
        Duration simulatedDelay,
        ExecutorProperties executor
) {

    public record ExecutorProperties(
            int corePoolSize,
            int maxPoolSize,
            int queueCapacity
    ) {
    }
}
