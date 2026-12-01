package com.example.cqrs.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "cqrs")
public class CqrsProperties {

    /**
     * Artificial delay per event in the asynchronous read-model projection.
     * This makes the gap between the write and read models observable.
     */
    private long projectionDelayMs = 250;

    /** Create a few sample orders when the application starts. */
    private boolean seedOnStartup = true;

    public long getProjectionDelayMs() {
        return projectionDelayMs;
    }

    public void setProjectionDelayMs(long projectionDelayMs) {
        this.projectionDelayMs = projectionDelayMs;
    }

    public boolean isSeedOnStartup() {
        return seedOnStartup;
    }

    public void setSeedOnStartup(boolean seedOnStartup) {
        this.seedOnStartup = seedOnStartup;
    }
}
