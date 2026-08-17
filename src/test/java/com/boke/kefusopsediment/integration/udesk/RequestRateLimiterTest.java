package com.boke.kefusopsediment.integration.udesk;

import org.junit.jupiter.api.Test;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import static org.assertj.core.api.Assertions.assertThat;

class RequestRateLimiterTest {
    @Test
    void executesActionAndReturnsResult() {
        RequestRateLimiter limiter = new RequestRateLimiter(10, 1, Duration.ofSeconds(1));
        AtomicInteger calls = new AtomicInteger();

        int result = limiter.execute(calls::incrementAndGet);

        assertThat(result).isEqualTo(1);
        assertThat(calls).hasValue(1);
    }
}
