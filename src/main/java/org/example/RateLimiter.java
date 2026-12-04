package org.example;

import java.util.ArrayDeque;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

public class RateLimiter {
    private final int limit;
    private final ArrayDeque<Long> requestProcessed;
    private static final long ONE_SECOND = TimeUnit.SECONDS.toNanos(1);
    private final LongSupplier clock;

    public RateLimiter(int limit) {
        this(limit, System::nanoTime);
    }

    RateLimiter(int limit, LongSupplier clock) {   // package-private, for tests
        if (limit < 1) throw new IllegalArgumentException("Limit must be greater than 0");
        this.limit = limit;
        this.clock = clock;
        this.requestProcessed = new ArrayDeque<>();
    }

    public synchronized boolean allowRequest(){
        long now = clock.getAsLong();

        while(!requestProcessed.isEmpty() && now - requestProcessed.peekFirst() >= ONE_SECOND){
            requestProcessed.pollFirst();
        }

        if(requestProcessed.size() >= limit) return false;
        requestProcessed.add(now);
        return true;
    }
}