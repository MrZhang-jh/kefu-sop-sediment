package com.boke.kefusopsediment.service;

import com.boke.kefusopsediment.domain.RawMessage;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ConversationCleaningServiceTest {
    private final ConversationCleaningService service = new ConversationCleaningService();

    @Test
    void removesNoiseMasksSensitiveDataAndSplitsMultipleQuestions() {
        List<RawMessage> messages = List.of(
                message("1", "customer", "您好", 1),
                message("2", "customer", "我的手机号13800138000，广告点不开", 2),
                message("3", "agent", "请重新进入广告页面，点击播放按钮，已经处理完成", 3),
                message("4", "customer", "另外，怎么开票？邮箱test@example.com", 4),
                message("5", "agent", "请提交开票信息", 5));

        List<ConversationCleaningService.CleanedSegment> result = service.clean(messages);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).customerText()).contains("[手机号]").doesNotContain("13800138000");
        assertThat(result.get(0).validityStatus()).isEqualTo("ELIGIBLE");
        assertThat(result.get(1).customerText()).contains("[邮箱]").doesNotContain("test@example.com");
        assertThat(result.get(1).validityStatus()).isIn("ELIGIBLE", "CANDIDATE");
    }

    @Test
    void retainsQuestionWithoutAgentAnswerAsKnowledgeGap() {
        var result = service.clean(List.of(message("1", "customer", "为什么无法登录游戏？", 1)));

        assertThat(result).singleElement().satisfies(segment -> {
            assertThat(segment.qualityScore()).isZero();
            assertThat(segment.validityStatus()).isEqualTo("KNOWLEDGE_GAP");
            assertThat(segment.invalidReason()).isEqualTo("NO_AGENT_ANSWER");
            assertThat(segment.knowledgeGap()).isTrue();
            assertThat(segment.sourceMessageIds()).containsExactly("1");
        });
        assertThat(service.isValidConversation(result)).isFalse();
    }

    @Test
    void onlyCountsAnsweredCandidateOrEligibleSegmentsAsValidConversation() {
        var result = service.clean(List.of(
                message("1", "customer", "游戏充值成功但是金币没有到账，请帮忙核实", 1),
                message("2", "agent", "请提供订单号，我会查询到账记录并协助处理", 2)));

        assertThat(result).singleElement().extracting(ConversationCleaningService.CleanedSegment::validityStatus)
                .isIn("ELIGIBLE", "CANDIDATE");
        assertThat(service.isValidConversation(result)).isTrue();
    }

    @Test
    void rejectsGenericAgentAcknowledgement() {
        var result = service.clean(List.of(
                message("1", "customer", "充值扣款后元宝没有到账，怎么处理？", 1),
                message("2", "agent", "已反馈", 2)));

        assertThat(result).singleElement().satisfies(segment -> {
            assertThat(segment.validityStatus()).isEqualTo("INVALID");
            assertThat(segment.invalidReason()).isEqualTo("GENERIC_AGENT_REPLY");
        });
        assertThat(service.isValidConversation(result)).isFalse();
    }

    private RawMessage message(String id, String sender, String content, int sequence) {
        return new RawMessage(1L, id, sender, content, LocalDateTime.of(2026, 8, 14, 10, sequence),
                sequence, "hash-" + id, "{}");
    }
}
