package com.ecoquest.server;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** Counts events per key over a sliding time window, e.g. failed logins per cleaner ID. */
final class RateLimiter {
    private static final int MAX_KEYS = 50_000;

    private final int limit;
    private final long windowMillis;
    private final Map<String, Deque<Long>> hits = new HashMap<>();

    RateLimiter(int limit, long windowMillis) {
        this.limit = limit;
        this.windowMillis = windowMillis;
    }

    /** Records an event; false when the key already reached the limit (the event is not counted). */
    synchronized boolean tryHit(String key) {
        Deque<Long> times = recent(key, System.currentTimeMillis());
        if (times.size() >= limit) return false;
        times.addLast(System.currentTimeMillis());
        return true;
    }

    /** True when the key reached the limit within the window. */
    synchronized boolean isLimited(String key) {
        Deque<Long> times = hits.get(key);
        if (times == null) return false;
        return recent(key, System.currentTimeMillis()).size() >= limit;
    }

    /** Records an event without checking the limit. */
    synchronized void hit(String key) {
        recent(key, System.currentTimeMillis()).addLast(System.currentTimeMillis());
    }

    private Deque<Long> recent(String key, long now) {
        if (hits.size() > MAX_KEYS) purge(now);
        Deque<Long> times = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        while (!times.isEmpty() && now - times.peekFirst() > windowMillis) times.removeFirst();
        return times;
    }

    private void purge(long now) {
        for (Iterator<Deque<Long>> it = hits.values().iterator(); it.hasNext(); ) {
            Deque<Long> times = it.next();
            if (times.isEmpty() || now - times.peekLast() > windowMillis) it.remove();
        }
        if (hits.size() > MAX_KEYS) hits.clear();   // under a flood, forget rather than run out of memory
    }
}
