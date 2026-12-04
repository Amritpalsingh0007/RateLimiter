package org.example;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;


public class RateLimiterTest {

    @Test
    public void shouldAcceptNRequestInOneSecond(){
        RateLimiter rateLimiter = new RateLimiter(5);
        assertTrue(rateLimiter.allowRequest());
        assertTrue(rateLimiter.allowRequest());
        assertTrue(rateLimiter.allowRequest());
        assertTrue(rateLimiter.allowRequest());
        assertTrue(rateLimiter.allowRequest());
    }

    @Test
    public void shouldNotExceedNRequestInOneSecond(){
        RateLimiter rateLimiter = new RateLimiter(3);
        //Should accept 3 requests per second
        assertTrue(rateLimiter.allowRequest());
        assertTrue(rateLimiter.allowRequest());
        assertTrue(rateLimiter.allowRequest());
        //Should reject the 4th request
        assertFalse(rateLimiter.allowRequest());
    }

    @Test
    public void shouldOnlyConfigureValidLimit(){
        assertThrows(IllegalArgumentException.class, () -> {
            new RateLimiter(0); //Invalid limit 0.
        });
    }

    @Test
    public void shouldAllowAgainOnlyAfterOneSecond() {
        AtomicLong time = new AtomicLong();
        RateLimiter limiter = new RateLimiter(1, time::get);

        assertTrue(limiter.allowRequest());
        time.set(999_999_999L);
        assertFalse(limiter.allowRequest());
        time.set(1_000_000_000L);
        assertTrue(limiter.allowRequest());
    }

    @RepeatedTest(20)
    public void shouldNotExceedLimitWithConcurrentRequest() throws Exception {
        int limit = 10;
        int threadCount = 100;

        RateLimiter limiter = new RateLimiter(limit, () -> 0L); // frozen time
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);

        try {
            List<Future<Boolean>> results = new ArrayList<>();

            for (int i = 0; i < threadCount; i++) {
                results.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();               // wait for the release
                    return limiter.allowRequest();
                }));
            }

            assertTrue(ready.await(5, TimeUnit.SECONDS), "Threads did not become ready");
            start.countDown();                   // release all together

            int allowed = 0;
            for (Future<Boolean> result : results) {
                if (result.get(5, TimeUnit.SECONDS)) { // rethrows task failures
                    allowed++;
                }
            }

            assertEquals(limit, allowed, "Exactly " + limit + " requests should be allowed");
        } finally {
            executor.shutdownNow();
        }
    }
}
