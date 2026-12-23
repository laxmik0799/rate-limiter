package io.github.laxmik0799.ratelimiter;

import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Thread-safe, in-memory rate limiter that gives every user a separate
 * {@link TokenBucket}.
 */
public final class RateLimiter {

    private final long capacity;
    private final double tokensPerSecond;
    private final LongSupplier nanoClock;
    private final ConcurrentHashMap<String, TokenBucket> buckets = new ConcurrentHashMap<>();

    /**
     * @param capacity        largest burst a user can make at once
     * @param tokensPerSecond steady rate allowed after the burst is used up
     */
    public RateLimiter(long capacity, double tokensPerSecond) {
        // nanoTime only moves forward; currentTimeMillis can jump if the system clock changes.
        this(capacity, tokensPerSecond, System::nanoTime);
    }

    /** Lets tests supply a fake clock, so they never need to sleep. */
    RateLimiter(long capacity, double tokensPerSecond, LongSupplier nanoClock) {
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be at least 1");
        }
        if (!(tokensPerSecond > 0) || Double.isInfinite(tokensPerSecond)) {
            throw new IllegalArgumentException("tokensPerSecond must be a positive number");
        }
        this.capacity = capacity;
        this.tokensPerSecond = tokensPerSecond;
        this.nanoClock = Objects.requireNonNull(nanoClock, "nanoClock");
    }

    /** Returns true if this user's request is allowed, false if it should be rejected. */
    public boolean tryAcquire(String userId) {
        Objects.requireNonNull(userId, "userId");
        boolean[] allowed = new boolean[1];

        // compute() runs atomically for a key: two threads can never update the
        // same user's bucket at once, while most other users are not blocked.
        buckets.compute(userId, (id, existing) -> {
            long now = nanoClock.getAsLong();
            TokenBucket bucket = existing != null
                    ? existing
                    : new TokenBucket(capacity, tokensPerSecond, now);
            allowed[0] = bucket.tryConsume(now);
            return bucket;
        });
        return allowed[0];
    }

    /**
     * Deletes buckets that have refilled completely, so the map does not grow
     * forever. Call it from a scheduler, for example once a minute.
     */
    public void removeIdleUsers() {
        for (String userId : buckets.keySet()) {
            // Returning null removes the entry, atomically with tryAcquire().
            buckets.computeIfPresent(userId,
                    (id, bucket) -> bucket.isFull(nanoClock.getAsLong()) ? null : bucket);
        }
    }

    /** Number of users currently held in memory. */
    public int trackedUsers() {
        return buckets.size();
    }
}
