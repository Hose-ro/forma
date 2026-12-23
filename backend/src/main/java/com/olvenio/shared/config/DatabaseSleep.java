package com.olvenio.shared.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Lets the serverless database scale to zero (Neon suspends it after 5 idle minutes and bills awake time).
 * Background jobs keep their pace while visitors or webhooks are around; with nobody around they run only in the
 * first minutes of each hour, so the database wakes once an hour instead of never sleeping.
 */
public final class DatabaseSleep {
    static final long ACTIVE_MILLIS = 5 * 60_000;
    static final long IDLE_WINDOW_MINUTES = 3;

    static volatile boolean enabled;
    private static volatile long lastRequest;

    private DatabaseSleep() {}

    /** Called for every API request except the platform health check. */
    public static void sawRequest() { lastRequest = System.currentTimeMillis(); }

    /** True when a background job should skip this tick and leave the database asleep. */
    public static boolean letItSleep() { return letItSleep(System.currentTimeMillis()); }

    static boolean letItSleep(long now) {
        return enabled && now - lastRequest >= ACTIVE_MILLIS && (now / 60_000) % 60 >= IDLE_WINDOW_MINUTES;
    }

    static void lastRequestAt(long millis) { lastRequest = millis; }

    @Component
    static class Settings {
        Settings(@Value("${app.jobs.let-database-sleep:false}") boolean on) { enabled = on; }
    }
}
