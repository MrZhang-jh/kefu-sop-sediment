package com.boke.kefusopsediment.integration.ai;

import com.boke.kefusopsediment.config.AiProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import java.util.List;
import java.util.Map;

@Component
public class AiClient {
    private final RestClient client;
    private final AiProperties properties;
    private final ObjectMapper objectMapper;

    public AiClient(@Qualifier("aiRestClient") RestClient client, AiProperties properties, ObjectMapper objectMapper) {
        this.client = client;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public String complete(String systemPrompt, String userPrompt) {
        requireEnabled();
        JsonNode response = client.post().uri("/v1/chat/completions")
                .body(Map.of("model", properties.chatModel(), "temperature", 0.1,
                        "messages", List.of(Map.of("role", "system", "content", systemPrompt),
                                Map.of("role", "user", "content", userPrompt))))
                .retrieve().body(JsonNode.class);
        JsonNode content = response == null ? null : response.at("/choices/0/message/content");
        if (content == null || content.isMissingNode() || content.asText().isBlank()) {
            throw new IllegalStateException("LLM 未返回有效内容");
        }
        return content.asText().trim();
    }

    public float[] embedding(String text) {
        requireEnabled();
        JsonNode response = client.post().uri("/v1/embeddings")
                .body(Map.of("model", properties.embeddingModel(), "input", text))
                .retrieve().body(JsonNode.class);
        JsonNode values = response == null ? null : response.at("/data/0/embedding");
        if (values == null || !values.isArray() || values.size() != 1536) {
            throw new IllegalStateException("向量模型必须返回 1536 维向量");
        }
        float[] result = new float[values.size()];
        for (int i = 0; i < values.size(); i++) result[i] = values.get(i).floatValue();
        return result;
    }

    public JsonNode json(String content) {
        try {
            String normalized = content.replaceFirst("(?s)^```(?:json)?\\s*", "").replaceFirst("(?s)\\s*```$", "");
            return objectMapper.readTree(normalized);
        } catch (Exception exception) {
            throw new IllegalStateException("LLM 返回内容不是合法 JSON", exception);
        }
    }

    private void requireEnabled() {
        if (!properties.enabled() || properties.apiKey() == null || properties.apiKey().isBlank()) {
            throw new IllegalStateException("未启用 AI，请配置 AI_ENABLED=true 和 AI_API_KEY");
        }
    }
}
