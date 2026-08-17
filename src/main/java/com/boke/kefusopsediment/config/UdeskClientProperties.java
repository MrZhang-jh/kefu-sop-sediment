package com.boke.kefusopsediment.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;
import java.time.Duration;

@Validated
@ConfigurationProperties(prefix = "app.udesk")
public record UdeskClientProperties(
        @NotBlank String baseUrl,
        String authorization,
        String secret,
        Duration connectTimeout,
        Duration readTimeout,
        @Valid Retry retry,
        @Valid Endpoint tickets,
        @Valid Endpoint sessions,
        @Valid Endpoint sessionDetails
) {
    public UdeskClientProperties {
        connectTimeout = connectTimeout == null ? Duration.ofSeconds(2) : connectTimeout;
        readTimeout = readTimeout == null ? Duration.ofSeconds(5) : readTimeout;
        retry = retry == null ? new Retry(3, Duration.ofSeconds(1), Duration.ofSeconds(8)) : retry;
    }

    public record Retry(
            @Min(1) int maxAttempts,
            Duration initialBackoff,
            Duration maxBackoff
    ) {
        public Retry {
            initialBackoff = initialBackoff == null ? Duration.ofSeconds(1) : initialBackoff;
            maxBackoff = maxBackoff == null ? Duration.ofSeconds(8) : maxBackoff;
            if (initialBackoff.isNegative() || initialBackoff.isZero()
                    || maxBackoff.isNegative() || maxBackoff.isZero()
                    || initialBackoff.compareTo(maxBackoff) > 0) {
                throw new IllegalArgumentException("retry backoff configuration is invalid");
            }
        }
    }

    public record Endpoint(
            @NotBlank String path,
            @DecimalMin(value = "0.1") double qps,
            @Min(1) int maxConcurrent,
            Duration maxWait
    ) {
        public Endpoint {
            maxWait = maxWait == null ? Duration.ofSeconds(5) : maxWait;
        }
    }
}
