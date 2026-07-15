package com.interview.backend.service;

import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Simple in-memory OTP request limiter (per email / per IP).
 * Resets on server restart — enough to stop spam cost abuse.
 */
@Component
public class OtpRateLimiter {

    private static final long WINDOW_MS = 60L * 60L * 1000L; // 1 hour
    private static final int MAX_PER_EMAIL_PER_HOUR = 5;
    private static final int MAX_PER_IP_PER_HOUR = 15;

    private final Map<String, Deque<Long>> byEmail = new ConcurrentHashMap<>();
    private final Map<String, Deque<Long>> byIp = new ConcurrentHashMap<>();

    public void checkEmail(String email) {
        check(byEmail, normalize(email), MAX_PER_EMAIL_PER_HOUR,
                "Too many OTP requests for this email. Please try again after an hour.");
    }

    public void checkIp(String ip) {
        if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip)) {
            return;
        }
        check(byIp, normalize(ip), MAX_PER_IP_PER_HOUR,
                "Too many OTP requests from this network. Please try again later.");
    }

    public void recordSuccess(String email, String ip) {
        long now = System.currentTimeMillis();
        record(byEmail, normalize(email), now);
        if (ip != null && !ip.isBlank() && !"unknown".equalsIgnoreCase(ip)) {
            record(byIp, normalize(ip), now);
        }
    }

    private void check(Map<String, Deque<Long>> map, String key, int max, String message) {
        long now = System.currentTimeMillis();
        Deque<Long> q = map.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            prune(q, now);
            if (q.size() >= max) {
                throw new IllegalArgumentException(message);
            }
        }
    }

    private void record(Map<String, Deque<Long>> map, String key, long now) {
        Deque<Long> q = map.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            prune(q, now);
            q.addLast(now);
        }
    }

    private void prune(Deque<Long> q, long now) {
        Iterator<Long> it = q.iterator();
        while (it.hasNext()) {
            if (now - it.next() > WINDOW_MS) {
                it.remove();
            } else {
                break;
            }
        }
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase();
    }
}
