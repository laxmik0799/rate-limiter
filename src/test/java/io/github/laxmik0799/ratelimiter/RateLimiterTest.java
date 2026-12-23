package io.github.laxmik0799.ratelimiter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class RateLimiterTest {

    private static final long ONE_SECOND = 1_000_000_000L;

    private final AtomicLong clock = new AtomicLong();

    private RateLimiter limiter(long capacity, double tokensPerSecond) {
        return new RateLimiter(capacity, tokensPerSecond, clock::get);
    }

    @Test
    void allowsABurstUpToCapacityThenRejects() {
        RateLimiter limiter = limiter(3, 1);

        assertTrue(limiter.tryAcquire("asha"));
        assertTrue(limiter.tryAcquire("asha"));
        assertTrue(limiter.tryAcquire("asha"));
        assertFalse(limiter.tryAcquire("asha"));
    }

    @Test
    void refillsAsTimePasses() {
        RateLimiter limiter = limiter(1, 2);
        assertTrue(limiter.tryAcquire("asha"));
        assertFalse(limiter.tryAcquire("asha"));

        clock.addAndGet(ONE_SECOND / 4); // only half a token
        assertFalse(limiter.tryAcquire("asha"));

        clock.addAndGet(ONE_SECOND / 4); // now a whole token
        assertTrue(limiter.tryAcquire("asha"));
    }

    @Test
    void neverStoresMoreThanCapacity() {
        RateLimiter limiter = limiter(2, 10);
        limiter.tryAcquire("asha");
        clock.addAndGet(60 * ONE_SECOND);

        assertTrue(limiter.tryAcquire("asha"));
        assertTrue(limiter.tryAcquire("asha"));
        assertFalse(limiter.tryAcquire("asha"));
    }

    @Test
    void oneUserDoesNotAffectAnother() {
        RateLimiter limiter = limiter(1, 1);
        assertTrue(limiter.tryAcquire("asha"));
        assertFalse(limiter.tryAcquire("asha"));

        assertTrue(limiter.tryAcquire("ravi"));
    }

    @Test
    void removesOnlyUsersWhoseBucketsAreFullAgain() {
        RateLimiter limiter = limiter(2, 1);
        limiter.tryAcquire("asha");
        clock.addAndGet(ONE_SECOND);
        limiter.tryAcquire("ravi");

        limiter.removeIdleUsers();

        assertEquals(1, limiter.trackedUsers());
        assertTrue(limiter.tryAcquire("ravi"));
        assertFalse(limiter.tryAcquire("ravi")); // ravi's used token was not forgotten
    }

    @Test
    void neverAllowsExtraRequestsUnderConcurrentLoad() throws Exception {
        int capacity = 100;
        int threads = 16;
        int requestsPerThread = 1_000;
        RateLimiter limiter = limiter(capacity, 1); // the clock is frozen, so nothing refills

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Integer>> results = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                results.add(pool.submit(() -> {
                    start.await();
                    int allowed = 0;
                    for (int i = 0; i < requestsPerThread; i++) {
                        if (limiter.tryAcquire("asha")) {
                            allowed++;
                        }
                    }
                    return allowed;
                }));
            }
            start.countDown();

            int total = 0;
            for (Future<Integer> result : results) {
                total += result.get();
            }
            assertEquals(capacity, total);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void rejectsInvalidSettings() {
        assertThrows(IllegalArgumentException.class, () -> new RateLimiter(0, 1));
        assertThrows(IllegalArgumentException.class, () -> new RateLimiter(1, 0));
        assertThrows(IllegalArgumentException.class, () -> new RateLimiter(1, Double.NaN));
    }
}
