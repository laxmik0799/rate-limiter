package io.github.laxmik0799.ratelimiter;

/**
 * One user's bucket. It starts full, each request takes one token, and tokens
 * come back at a steady rate until the bucket is full again.
 *
 * <p>There is no background timer. Missing tokens are worked out from the time
 * that has passed whenever the bucket is used ("lazy refill").
 *
 * <p>This class is NOT thread-safe on its own. {@link RateLimiter} makes sure
 * that only one thread touches a given bucket at a time.
 */
final class TokenBucket {

    private static final double NANOS_PER_SECOND = 1_000_000_000.0;

    private final long capacity;
    private final double tokensPerSecond;

    private double tokens;
    private long lastRefillNanos;

    TokenBucket(long capacity, double tokensPerSecond, long nowNanos) {
        this.capacity = capacity;
        this.tokensPerSecond = tokensPerSecond;
        this.tokens = capacity;
        this.lastRefillNanos = nowNanos;
    }

    /** Takes one token if there is one. Returns false if the bucket is empty. */
    boolean tryConsume(long nowNanos) {
        refill(nowNanos);
        if (tokens < 1.0) {
            return false;
        }
        tokens -= 1.0;
        return true;
    }

    /** A full bucket behaves exactly like a new one, so it is safe to delete. */
    boolean isFull(long nowNanos) {
        refill(nowNanos);
        return tokens >= capacity;
    }

    private void refill(long nowNanos) {
        long elapsedNanos = nowNanos - lastRefillNanos;
        if (elapsedNanos <= 0) {
            return;
        }
        double earned = elapsedNanos / NANOS_PER_SECOND * tokensPerSecond;
        tokens = Math.min(capacity, tokens + earned);
        lastRefillNanos = nowNanos;
    }
}
