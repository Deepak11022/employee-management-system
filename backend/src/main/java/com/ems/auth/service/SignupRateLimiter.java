package com.ems.auth.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;

/** Bounded per-IP fixed-window signup throttle (per application instance). No request content is stored/logged. */
@Component
public class SignupRateLimiter {

    private final ConcurrentHashMap<String, FixedWindow> windows = new ConcurrentHashMap<>();
    private final int maxRequestsPerWindow;
    private final long windowMillis;

    public SignupRateLimiter(@Value("${ems.auth.signup-rate-limit.max-requests:5}") int maxRequestsPerWindow,
                             @Value("${ems.auth.signup-rate-limit.window-seconds:300}") int windowSeconds) {
        this.maxRequestsPerWindow = maxRequestsPerWindow;
        this.windowMillis = Math.max(1, windowSeconds) * 1000L;
    }

    public boolean tryAcquire(String key) {
        if (maxRequestsPerWindow <= 0) return true;   // explicitly disabled; documented
        String bucket = key == null || key.isBlank() ? "unknown" : key;
        long now = System.currentTimeMillis();
        if (windows.size() > 1000) windows.entrySet().removeIf(e -> now - e.getValue().startMillis > windowMillis);
        FixedWindow window = windows.computeIfAbsent(bucket, k -> new FixedWindow(now));
        synchronized (window) {
            if (now - window.startMillis >= windowMillis) { window.startMillis = now; window.count = 0; }
            if (window.count >= maxRequestsPerWindow) return false;
            window.count++;
            return true;
        }
    }

    private static final class FixedWindow { long startMillis; int count; FixedWindow(long startMillis) { this.startMillis = startMillis; } }
}
