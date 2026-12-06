package com.javadocassistant.api.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/** Au plus {@code maxRequests} requêtes par clé (adresse IP) sur une fenêtre glissante, en mémoire. */
public final class SlidingWindowLimiter {

    private static final int SWEEP_THRESHOLD = 10_000;

    /** @param retryAfter attente avant la prochaine requête acceptée (zéro si acceptée) */
    public record Decision(boolean allowed, Duration retryAfter) {
    }

    private final int maxRequests;
    private final Duration window;
    private final Clock clock;
    private final Map<String, Deque<Instant>> hits = new HashMap<>();

    public SlidingWindowLimiter(int maxRequests, Duration window, Clock clock) {
        if (maxRequests <= 0 || window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException("limite et fenêtre doivent être positives");
        }
        this.maxRequests = maxRequests;
        this.window = window;
        this.clock = clock;
    }

    /** Enregistre la requête si la limite n'est pas atteinte. */
    public synchronized Decision tryAcquire(String key) {
        var now = clock.instant();
        if (hits.size() > SWEEP_THRESHOLD) {
            hits.values().removeIf(times -> expired(times, now));
        }
        var times = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        expired(times, now);
        if (times.size() >= maxRequests) {
            var wait = Duration.between(now, times.peekFirst().plus(window));
            return new Decision(false, wait.isNegative() ? Duration.ZERO : wait);
        }
        times.addLast(now);
        return new Decision(true, Duration.ZERO);
    }

    /** Retire les requêtes sorties de la fenêtre ; vrai si la file est vide ensuite. */
    private boolean expired(Deque<Instant> times, Instant now) {
        var limit = now.minus(window);
        while (!times.isEmpty() && !times.peekFirst().isAfter(limit)) {
            times.removeFirst();
        }
        return times.isEmpty();
    }
}
