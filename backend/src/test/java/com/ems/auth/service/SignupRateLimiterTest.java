package com.ems.auth.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SignupRateLimiterTest {

    @Test
    void perUserLimitAndExplicitDisable() {
        SignupRateLimiter limiter = new SignupRateLimiter(1, 60);
        assertThat(limiter.tryAcquire("client-a")).isTrue();
        assertThat(limiter.tryAcquire("client-a")).isFalse();
        assertThat(limiter.tryAcquire("client-b")).isTrue();

        SignupRateLimiter disabled = new SignupRateLimiter(0, 60);
        for (int i = 0; i < 3; i++) assertThat(disabled.tryAcquire("x")).isTrue();
    }
}
