package com.boke.kefusopsediment.integration.udesk;

import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Supplier;

public class RequestRateLimiter {
    private final long intervalNanos;
    private final long maxWaitNanos;
    private final Semaphore concurrency;
    private long nextPermitNanos;

    public RequestRateLimiter(double qps, int maxConcurrent, Duration maxWait) {
        if (qps <= 0 || maxConcurrent <= 0 || maxWait.isNegative()) {
            throw new IllegalArgumentException("rate limit configuration must be positive");
        }
        this.intervalNanos = Math.max(1, (long) (TimeUnit.SECONDS.toNanos(1) / qps));
        this.maxWaitNanos = maxWait.toNanos();
        this.concurrency = new Semaphore(maxConcurrent, true);
    }

    public <T> T execute(Supplier<T> action) {
        boolean acquired = false;
        try {
            acquired = concurrency.tryAcquire(maxWaitNanos, TimeUnit.NANOSECONDS);
            if (!acquired) {
                throw new UdeskRateLimitException("Udesk request rejected: concurrent request limit reached");
            }
            awaitPermit();
            return action.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UdeskRateLimitException("Udesk request interrupted while waiting for rate limit permit");
        } finally {
            if (acquired) concurrency.release();
        }
    }

    private void awaitPermit() {
        long waitNanos;
        synchronized (this) {
            long now = System.nanoTime();
            waitNanos = Math.max(0, nextPermitNanos - now);
            if (waitNanos > maxWaitNanos) {
                throw new UdeskRateLimitException("Udesk request rejected: QPS wait time exceeded");
            }
            nextPermitNanos = Math.max(now, nextPermitNanos) + intervalNanos;
        }
        if (waitNanos > 0) LockSupport.parkNanos(waitNanos);
        if (Thread.currentThread().isInterrupted()) {
            throw new UdeskRateLimitException("Udesk request interrupted while waiting for QPS permit");
        }
    }
}
