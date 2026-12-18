package com.unitbv.myquiz.auth.config;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LoginAttemptRateLimiterTest {

    @Test
    void limitsEachAddressAndResetsAfterTheWindow() {
        AtomicLong clock = new AtomicLong(1_000L);
        LoginAttemptRateLimiter limiter = new LoginAttemptRateLimiter(2, 10_000L, clock::get);

        assertEquals(0, limiter.acquire("192.0.2.1"));
        assertEquals(0, limiter.acquire("192.0.2.1"));
        assertEquals(10, limiter.acquire("192.0.2.1"));
        assertEquals(0, limiter.acquire("192.0.2.2"));

        clock.addAndGet(10_000L);
        assertEquals(0, limiter.acquire("192.0.2.1"));
    }
}
