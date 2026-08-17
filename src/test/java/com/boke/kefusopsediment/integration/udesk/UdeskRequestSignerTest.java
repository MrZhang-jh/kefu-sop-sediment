package com.boke.kefusopsediment.integration.udesk;

import com.boke.kefusopsediment.config.UdeskClientProperties;
import org.junit.jupiter.api.Test;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;

class UdeskRequestSignerTest {
    @Test
    void signsInOriginalOrderAndAppendsSignLast() {
        UdeskRequestSigner signer = signer("example-secret");
        LinkedHashMap<String, Object> query = new LinkedHashMap<>();
        query.put("page", 1);
        query.put("page_size", 100);
        query.put("sign", "old-sign");

        Map<String, Object> signed = signer.sign(query);

        assertThat(signed.keySet()).containsExactly("page", "page_size", "sign");
        assertThat(signed.get("sign")).isEqualTo("6d6b926c538fa4545a6c18c202d61e6c");
    }

    @Test
    void usesKeyAsValueForEmptyParameter() {
        UdeskRequestSigner signer = signer("example-secret");

        Map<String, Object> signed = signer.sign(new LinkedHashMap<>(Map.of("empty", "")));

        assertThat(signed.get("sign")).isEqualTo("80ad089a8dbdb1cbde63563ceb692a8a");
    }

    private UdeskRequestSigner signer(String secret) {
        UdeskClientProperties.Endpoint endpoint = new UdeskClientProperties.Endpoint("/test", 1, 1, Duration.ofSeconds(1));
        return new UdeskRequestSigner(new UdeskClientProperties("https://example.com", null, secret,
                Duration.ofSeconds(1), Duration.ofSeconds(1),
                new UdeskClientProperties.Retry(3, Duration.ofSeconds(1), Duration.ofSeconds(8)),
                endpoint, endpoint, endpoint));
    }
}
