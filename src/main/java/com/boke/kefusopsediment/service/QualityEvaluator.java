package com.boke.kefusopsediment.service;

import com.boke.kefusopsediment.domain.InvalidReason;
import org.springframework.stereotype.Component;
import java.util.Locale;
import java.util.Set;

@Component
public class QualityEvaluator {
    private static final Set<String> VALID_SENDERS = Set.of("customer", "agent", "sys");
    private static final Set<String> NOISE_TEXTS = Set.of("您好", "你好", "谢谢", "在吗", "收到", "好的", "嗯", "哦");

    public InvalidReason evaluateMessage(String sender, String content) {
        if (!VALID_SENDERS.contains(sender.toLowerCase(Locale.ROOT))) {
            return InvalidReason.SENDER_INVALID;
        }
        if (content == null || content.isBlank()) {
            return InvalidReason.EMPTY_CONTENT;
        }
        String normalized = content.replaceAll("<[^>]+>", "")
                .replaceAll("[\\p{P}\\p{S}\\s]+", "")
                .trim();
        if (normalized.isEmpty() || NOISE_TEXTS.contains(normalized)) {
            return InvalidReason.NOISE_ONLY;
        }
        return InvalidReason.NONE;
    }
}
