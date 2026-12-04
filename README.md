# Rate Limiter

A thread-safe rate limiter for calls to external sales-channel APIs.
`allowRequest()` returns `true` if the call is within the limit of N calls per
second, and `false` otherwise. It does not block or queue rejected calls.

## Usage

```java
RateLimiter limiter = new RateLimiter(5); // at most 5 calls per second

if (limiter.allowRequest()) {
    // call the channel API
}
```

Use one shared instance per channel. A limit below 1 throws
`IllegalArgumentException`.

## Approach

The limiter keeps a sliding window log: a queue of timestamps of allowed calls.
On each call it:

1. Removes timestamps that are one second old or older.
2. Rejects the call if N timestamps remain.
3. Otherwise records the current time and allows the call.

This enforces the limit over any rolling one-second window. A fixed window
counter could allow up to 2N calls around a window boundary.

## Thread safety

- `allowRequest()` is `synchronized`, so the three steps above happen as one
  atomic operation. Two threads cannot both take the last free slot.
- The time is read inside the lock, so timestamps are stored in order.
- `System.nanoTime()` is used because changes to the wall clock do not affect it.

## Testing

The time source can be injected through a package-private constructor.
Production code uses `System::nanoTime`; tests supply a fake clock.

- Window expiry is tested at the exact boundary without sleeping.
- The concurrency test freezes time, releases the threads together, checks that
  exactly N calls succeed, and is repeated 20 times.

Passing concurrency tests cannot prove thread safety. The guarantee comes from
the synchronization described above.

## Trade-offs and assumptions

- "Per second" is read as any rolling one-second window, not a calendar second.
- Rejected calls do not count towards the limit.
- Memory use is O(N) per limiter, which may matter for very large N.
- A single lock is simple, but could become a bottleneck under heavy contention.

## Things I am unsure about

- **Multiple service instances:** the limit applies within one JVM only. Several
  instances would need a shared limiter, for example one backed by Redis.

  *Example:* the channel allows 10 calls per second and we run 3 instances, each
  with its own limiter set to 10. Together they could send 30 calls in a second,
  and the channel would block us.

- **Channel-side timing:** the limit applies when a call is allowed, not when it
  reaches the channel. Network delays could bunch calls together, so a limit
  slightly below the channel's N may be safer.

  *Example:* with N = 2, we send two calls at 0.0 s and two more at 1.0 s. If the
  first pair takes 300 ms to arrive and the second pair takes 10 ms, they arrive
  at 0.30 s and 1.01 s. The channel sees 4 calls within 0.71 s.

- **Channel counting rules:** a channel might also count failed or retried calls.
  I assume each attempt, including a retry, must call `allowRequest()` first.

  *Example:* with N = 5, we make 5 calls and one fails. Retrying it immediately
  without calling `allowRequest()` would be a 6th call in the same second.

## Running tests

```bash
mvn test
```