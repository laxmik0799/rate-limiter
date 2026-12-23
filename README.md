# Rate Limiter

A thread-safe, in-memory rate limiter in Java 17. It uses the **Token Bucket** algorithm and gives every user a separate limit.

```java
RateLimiter limiter = new RateLimiter(5, 2); // bursts of 5, then 2 requests per second

if (limiter.tryAcquire(userId)) {
    // handle the request
} else {
    // reject it, for example with HTTP 429
}
```

## How it works

1. Each user gets a bucket that starts full.
2. Each request takes one token. An empty bucket means the request is rejected.
3. Tokens come back at a steady rate, up to the bucket's capacity.

There is no background timer. When a request arrives, the bucket works out how many tokens it has earned since its last use, so each check takes O(1) time on average.

## Design decisions

| Decision | Reason |
|---|---|
| Token Bucket, not a fixed window | A fixed window can let through twice the limit around the moment it resets. Token Bucket allows a controlled burst and then a steady rate. |
| `ConcurrentHashMap.compute()` | A concurrent map protects the map, but not the bucket inside it. `compute()` runs atomically for each key, so two threads cannot spend the same token. |
| `System.nanoTime()` | It only moves forward. The wall clock can jump when the system time changes. |
| Clock passed in for tests | Tests move time forward themselves, so they are fast and never sleep. |
| `removeIdleUsers()` | Without it, the map would keep every user forever. A full bucket behaves like a new one, so deleting it loses nothing. |

## Limitations

- State lives in one JVM. Several servers would each apply their own limit; sharing it would need something like Redis.
- `removeIdleUsers()` must be called by the application, for example from a scheduler.

## Run it

Needs Java 17+ and Maven.

```bash
mvn test
mvn -q compile
java -cp target/classes io.github.laxmik0799.ratelimiter.Demo
```
