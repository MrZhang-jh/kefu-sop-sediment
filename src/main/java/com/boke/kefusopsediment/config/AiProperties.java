package com.boke.kefusopsediment.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import java.time.Duration;

@ConfigurationProperties(prefix = "app.ai")
public record AiProperties(boolean enabled, String baseUrl, String apiKey, String chatModel,
                           String embeddingModel, double similarityThreshold, Duration timeout) {
    public AiProperties {
        baseUrl = baseUrl == null ? "https://api.openai.com" : baseUrl;
        chatModel = chatModel == null ? "gpt-4.1-mini" : chatModel;
        embeddingModel = embeddingModel == null ? "text-embedding-3-small" : embeddingModel;
        similarityThreshold = similarityThreshold <= 0 ? 0.85 : similarityThreshold;
        timeout = timeout == null ? Duration.ofSeconds(60) : timeout;
    }
}
