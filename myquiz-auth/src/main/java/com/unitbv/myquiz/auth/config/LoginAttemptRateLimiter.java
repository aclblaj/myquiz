package com.unitbv.myquiz.auth.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

/** Per-process fixed-window limiter for public login requests. */
@Component
public class LoginAttemptRateLimiter {
    private static final int MAX_CLIENTS = 10_000;
    private final int capacity;
    private final long windowMillis;
    private final LongSupplier clock;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final AtomicLong requests = new AtomicLong();

    @Autowired
    public LoginAttemptRateLimiter(
            @Value("${myquiz.auth.rate-limit.login.capacity:10}") int capacity,
            @Value("${myquiz.auth.rate-limit.login.window-ms:60000}") long windowMillis) {
        this(capacity, windowMillis, () -> System.nanoTime() / 1_000_000L);
    }

    LoginAttemptRateLimiter(int capacity, long windowMillis, LongSupplier clock) {
        if (capacity < 1 || capacity >= MAX_CLIENTS || windowMillis < 1) {
            throw new IllegalArgumentException("Login rate-limit capacity and window must be positive");
        }
        this.capacity = capacity;
        this.windowMillis = windowMillis;
        this.clock = clock;
    }

    /** Returns zero when allowed; otherwise returns the retry delay in seconds. */
    public int acquire(String clientAddress) {
        long now = clock.getAsLong();
        if (requests.incrementAndGet() % 256 == 0) {
            windows.entrySet().removeIf(entry -> now - entry.getValue().startedAt >= windowMillis);
        }

        String key = clientAddress == null || clientAddress.isBlank() ? "unknown" : clientAddress;
        Window existing = windows.get(key);
        if (existing == null && windows.size() >= MAX_CLIENTS) {
            return retrySeconds(windowMillis);
        }

        Window updated = windows.compute(key, (ignored, current) -> {
            if (current == null || now - current.startedAt >= windowMillis) {
                return new Window(now, 1);
            }
            if (current.attempts >= capacity) {
                return new Window(current.startedAt, capacity + 1);
            }
            return new Window(current.startedAt, current.attempts + 1);
        });

        if (updated.attempts <= capacity) {
            return 0;
        }
        return retrySeconds(windowMillis - (now - updated.startedAt));
    }

    private int retrySeconds(long millis) {
        return (int) Math.max(1, Math.min(Integer.MAX_VALUE, (millis + 999) / 1000));
    }

    private record Window(long startedAt, int attempts) { }
}
