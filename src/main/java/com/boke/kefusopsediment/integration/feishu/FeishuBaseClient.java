package com.boke.kefusopsediment.integration.feishu;

import com.boke.kefusopsediment.config.FeishuProperties;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.Map;

@Component
public class FeishuBaseClient {
    private final RestClient client;
    private final FeishuProperties properties;

    public FeishuBaseClient(RestClient.Builder builder, FeishuProperties properties) {
        this.client = builder.baseUrl(properties.baseUrl()).build();
        this.properties = properties;
    }

    public String tenantToken() {
        requireConfigured();
        JsonNode response = client.post().uri("/open-apis/auth/v3/tenant_access_token/internal")
                .body(Map.of("app_id", properties.appId(), "app_secret", properties.appSecret()))
                .retrieve().body(JsonNode.class);
        ensureSuccess(response);
        return response.path("tenant_access_token").asText();
    }

    public JsonNode get(String path, String token) {
        try {
            JsonNode response = client.get().uri(path).header("Authorization", "Bearer " + token)
                    .retrieve().body(JsonNode.class);
            ensureSuccess(response);
            return response;
        } catch (RestClientResponseException exception) {
            if (exception.getResponseBodyAsString().contains("\"code\":131006")) {
                throw new IllegalStateException("飞书应用没有目标知识库节点的阅读权限；请将该自建应用加入知识库成员/管理员，或为目标节点授权后重试", exception);
            }
            throw new IllegalStateException("飞书接口调用失败（HTTP " + exception.getStatusCode().value() + "）", exception);
        }
    }

    private void requireConfigured() {
        if (properties.appId() == null || properties.appId().isBlank()
                || properties.appSecret() == null || properties.appSecret().isBlank()) {
            throw new IllegalStateException("请先配置 FEISHU_APP_ID 和 FEISHU_APP_SECRET");
        }
    }

    private void ensureSuccess(JsonNode response) {
        if (response == null || response.path("code").asInt(-1) != 0) {
            throw new IllegalStateException("飞书接口调用失败：" + (response == null ? "无响应" : response.path("msg").asText("未知错误")));
        }
    }
}
