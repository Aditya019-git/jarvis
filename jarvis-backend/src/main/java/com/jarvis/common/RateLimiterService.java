package com.jarvis.common;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory sliding-window rate limiter for login, uploads, AI calls and messaging handoffs (Section 10).
 */
@Service
public class RateLimiterService {

    private final Map<String, Deque<Long>> buckets = new ConcurrentHashMap<>();

    public void checkLimit(String bucketKey, int maxRequests, long windowSeconds) {
        long now = Instant.now().toEpochMilli();
        long cutoff = now - (windowSeconds * 1000L);
        Deque<Long> timestamps = buckets.computeIfAbsent(bucketKey, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst() < cutoff) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxRequests) {
                throw ApiException.tooManyRequests(
                        "Rate limit exceeded (" + maxRequests + " requests per " + windowSeconds + "s). Please retry shortly.");
            }
            timestamps.addLast(now);
        }
    }
}
