package com.boke.kefusopsediment.integration.udesk;

import com.boke.kefusopsediment.config.UdeskClientProperties;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.HttpClientErrorException;
import java.time.Duration;
import java.util.Map;
import java.util.function.Supplier;

@Component
public class UdeskApiClient {
    private final RestClient restClient;
    private final UdeskClientProperties properties;
    private final RequestRateLimiter ticketRateLimiter;
    private final RequestRateLimiter sessionRateLimiter;
    private final UdeskRequestSigner requestSigner;

    public UdeskApiClient(RestClient udeskRestClient, UdeskClientProperties properties,
                          @Qualifier("udeskTicketRateLimiter") RequestRateLimiter ticketRateLimiter,
                          @Qualifier("udeskSessionRateLimiter") RequestRateLimiter sessionRateLimiter,
                          UdeskRequestSigner requestSigner) {
        this.restClient = udeskRestClient;
        this.properties = properties;
        this.ticketRateLimiter = ticketRateLimiter;
        this.sessionRateLimiter = sessionRateLimiter;
        this.requestSigner = requestSigner;
    }

    public JsonNode fetchTickets(Map<String, ?> queryParameters) {
        return executeWithRetry(ticketRateLimiter, () -> get(properties.tickets().path(), queryParameters));
    }

    public JsonNode fetchSessions(Map<String, ?> queryParameters) {
        return executeWithRetry(sessionRateLimiter, () -> get(properties.sessions().path(), queryParameters));
    }

    public JsonNode fetchSubSessionDetail(Long subSessionId) {
        return executeWithRetry(sessionRateLimiter, () -> get(properties.sessionDetails().path(),
                Map.of("im_sub_session_id", subSessionId)));
    }

    private <T> T executeWithRetry(RequestRateLimiter limiter, Supplier<T> action) {
        Duration backoff = properties.retry().initialBackoff();
        for (int attempt = 1; ; attempt++) {
            try {
                return limiter.execute(action);
            } catch (HttpClientErrorException.TooManyRequests exception) {
                if (attempt >= properties.retry().maxAttempts()) throw exception;
                pause(backoff);
                backoff = backoff.multipliedBy(2);
                if (backoff.compareTo(properties.retry().maxBackoff()) > 0) {
                    backoff = properties.retry().maxBackoff();
                }
            }
        }
    }

    private void pause(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new UdeskRateLimitException("Udesk retry interrupted while waiting after HTTP 429");
        }
    }

    private JsonNode get(String path, Map<String, ?> queryParameters) {
        Map<String, Object> signedParameters = requestSigner.sign(queryParameters);
        return restClient.get()
                .uri(builder -> {
                    builder.path(path);
                    signedParameters.forEach(builder::queryParam);
                    return builder.build();
                })
                .retrieve()
                .body(JsonNode.class);
    }
}
