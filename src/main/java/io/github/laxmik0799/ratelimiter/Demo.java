package io.github.laxmik0799.ratelimiter;

/** Small console demo: a burst of 5, then a steady 2 requests per second. */
public final class Demo {

    private Demo() {
    }

    public static void main(String[] args) throws InterruptedException {
        RateLimiter limiter = new RateLimiter(5, 2);

        System.out.println("asha sends 7 requests at once:");
        for (int i = 1; i <= 7; i++) {
            print("asha", i, limiter.tryAcquire("asha"));
        }

        System.out.println("ravi has a separate bucket:");
        print("ravi", 1, limiter.tryAcquire("ravi"));

        System.out.println("asha waits one second, which earns 2 tokens:");
        Thread.sleep(1_000);
        for (int i = 8; i <= 10; i++) {
            print("asha", i, limiter.tryAcquire("asha"));
        }
    }

    private static void print(String user, int request, boolean allowed) {
        System.out.printf("  %s request %d -> %s%n", user, request, allowed ? "allowed" : "rejected");
    }
}
