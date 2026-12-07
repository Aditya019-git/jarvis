package com.jarvis.auth;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Tracks real-time Owner activity to power FR-079/FR-080 Owner-priority AI scheduling.
 */
@Component
public class OwnerActivityTracker {

    private final AtomicReference<Instant> lastOwnerActivity = new AtomicReference<>(null);

    public void markOwnerActive() {
        lastOwnerActivity.set(Instant.now());
    }

    public void setLastOwnerActivityForTest(Instant instant) {
        lastOwnerActivity.set(instant);
    }

    public Instant getLastOwnerActivity() {
        return lastOwnerActivity.get();
    }

    public boolean isOwnerActive(int inactivityTimeoutMinutes) {
        Instant last = lastOwnerActivity.get();
        if (last == null) {
            return false;
        }
        return Duration.between(last, Instant.now()).toMinutes() < Math.max(1, inactivityTimeoutMinutes);
    }
}
