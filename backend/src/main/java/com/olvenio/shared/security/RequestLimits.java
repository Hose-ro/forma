package com.olvenio.shared.security;

import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Fixed-window limiter. With a database the counters live in Postgres and are shared by every API
 * instance; without one, or while the database fails, a bounded in-memory map keeps limiting.
 * The memory map never evicts live counters to admit new keys.
 */
public final class RequestLimits {
    private record Window(long expiresAt, int count) {}
    private final Map<String, Window> windows = new HashMap<>();
    private final Clock clock;
    private final int capacity;
    private final JdbcTemplate db;
    private long nextCleanup;
    private volatile long nextDbCleanup;
    private volatile boolean warned;

    public RequestLimits() { this(Clock.systemUTC(), 50_000, null); }

    public RequestLimits(Clock clock, int capacity) { this(clock, capacity, null); }

    public RequestLimits(JdbcTemplate db) { this(Clock.systemUTC(), 50_000, db); }

    private RequestLimits(Clock clock, int capacity, JdbcTemplate db) {
        this.clock = clock;
        this.capacity = capacity;
        this.db = db;
    }

    /** Returns seconds until retry, or zero when admitted. Keys must be server-generated or hashed. */
    public long retryAfter(String key, int maximum, Duration duration) {
        if (db != null) {
            try {
                return shared(key, maximum, duration);
            } catch (DataAccessException e) {
                if (!warned) {
                    warned = true;
                    LoggerFactory.getLogger(RequestLimits.class).warn("Shared rate limits unavailable; limiting in memory", e);
                }
            }
        }
        return local(key, maximum, duration);
    }

    private long shared(String key, int maximum, Duration duration) {
        long now = clock.millis();
        if (now >= nextDbCleanup) {
            nextDbCleanup = now + 60_000;
            db.update("delete from request_limits where expires_at <= now()");
        }
        // One atomic upsert per call: an expired or new window restarts at 1, a live one counts up.
        var row = db.queryForMap("""
                insert into request_limits(key, expires_at, hits) values (?, now() + ? * interval '1 millisecond', 1)
                on conflict (key) do update set
                    hits = case when request_limits.expires_at <= now() then 1 else request_limits.hits + 1 end,
                    expires_at = case when request_limits.expires_at <= now() then excluded.expires_at
                        else request_limits.expires_at end
                returning hits, ceil(extract(epoch from expires_at - now()))::bigint as wait
                """, key, duration.toMillis());
        if (((Number) row.get("hits")).intValue() <= maximum) return 0;
        return Math.max(1, ((Number) row.get("wait")).longValue());
    }

    private synchronized long local(String key, int maximum, Duration duration) {
        long now = clock.millis();
        if (now >= nextCleanup) {
            windows.values().removeIf(w -> w.expiresAt() <= now);
            nextCleanup = now + 60_000;
        }
        Window w = windows.get(key);
        if (w == null || w.expiresAt() <= now) {
            if (w == null && windows.size() >= capacity) return 60;
            windows.put(key, new Window(now + duration.toMillis(), 1));
            return 0;
        }
        if (w.count() >= maximum) return Math.max(1, (w.expiresAt() - now + 999) / 1000);
        windows.put(key, new Window(w.expiresAt(), w.count() + 1));
        return 0;
    }
}
