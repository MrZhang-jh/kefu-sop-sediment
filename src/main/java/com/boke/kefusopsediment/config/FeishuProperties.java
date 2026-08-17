package com.boke.kefusopsediment.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.feishu")
public record FeishuProperties(String baseUrl, String appId, String appSecret) {}

