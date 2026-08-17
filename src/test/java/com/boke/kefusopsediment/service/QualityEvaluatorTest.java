package com.boke.kefusopsediment.service;

import com.boke.kefusopsediment.domain.InvalidReason;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class QualityEvaluatorTest {
    private final QualityEvaluator evaluator = new QualityEvaluator();

    @Test
    void identifiesUsefulAndNoiseMessages() {
        assertThat(evaluator.evaluateMessage("customer", "广告点了没有反应")).isEqualTo(InvalidReason.NONE);
        assertThat(evaluator.evaluateMessage("customer", "谢谢")).isEqualTo(InvalidReason.NOISE_ONLY);
        assertThat(evaluator.evaluateMessage("unknown", "有问题")).isEqualTo(InvalidReason.SENDER_INVALID);
        assertThat(evaluator.evaluateMessage("agent", " ")).isEqualTo(InvalidReason.EMPTY_CONTENT);
    }
}
