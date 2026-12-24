package com.krikbuzz.chat;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/** Sliding window: at most {@code limit} messages in any {@code windowMs} for each user. */
final class RateLimiter {
    private final int limit;
    private final long windowMs;
    private final Map<String, Deque<Long>> sent = new HashMap<>();

    RateLimiter(int limit, long windowMs) {
        this.limit = limit;
        this.windowMs = windowMs;
    }

    /** 0 when the message may be sent, otherwise the number of seconds to wait. */
    synchronized long tryAcquire(String user, long now) {
        Deque<Long> times = sent.computeIfAbsent(user, k -> new ArrayDeque<>());
        while (!times.isEmpty() && now - times.peekFirst() >= windowMs) times.pollFirst();
        if (times.size() >= limit) return Math.max(1, (windowMs - (now - times.peekFirst()) + 999) / 1000);
        times.addLast(now);
        return 0;
    }
}
