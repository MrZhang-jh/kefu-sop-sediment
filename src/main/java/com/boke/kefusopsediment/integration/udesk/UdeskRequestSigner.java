package com.boke.kefusopsediment.integration.udesk;

import com.boke.kefusopsediment.config.UdeskClientProperties;
import org.springframework.stereotype.Component;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

@Component
class UdeskRequestSigner {
    private final String secret;

    UdeskRequestSigner(UdeskClientProperties properties) {
        this.secret = properties.secret();
    }

    Map<String, Object> sign(Map<String, ?> parameters) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("UDESK_SECRET is not configured");
        }
        LinkedHashMap<String, Object> signed = new LinkedHashMap<>();
        parameters.forEach((key, value) -> {
            if (!"sign".equals(key)) signed.put(key, value);
        });
        String queryString = signed.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + signatureValue(entry.getKey(), entry.getValue()))
                .collect(Collectors.joining("&"));
        String source = queryString.isEmpty() ? secret : queryString + "&" + secret;
        signed.put("sign", md5(source));
        return signed;
    }

    private static String signatureValue(String key, Object value) {
        return value == null || value.toString().isEmpty() ? key : value.toString();
    }

    private static String md5(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("MD5").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 is unavailable", e);
        }
    }
}
