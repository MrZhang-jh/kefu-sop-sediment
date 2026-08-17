package com.boke.kefusopsediment.api;

import java.time.LocalDateTime;
import java.util.List;

public final class SessionManagementDtos {
    private SessionManagementDtos() {}

    public record SessionSummary(Long id, Long sessionId, Long subSessionId, String customerName,
                                 String agentNickName, LocalDateTime createdAt, LocalDateTime closedAt,
                                 String status, String platform, String gameProject, LocalDateTime projectClassifiedAt,
                                 Integer ticketNum, Boolean transferToAgent,
                                 long messageCount, boolean detailSynced, Boolean validConversation, String resolvedStateTitle,
                                 String resolvedStateName, String resolvedStateValue) {}

    public record MessageView(Long id, String sourceMessageId, String sender, String messageType,
                              String content, LocalDateTime createdAt, int sequenceNo) {}

    public record SessionDetail(SessionSummary session, List<MessageView> messages) {}

    public record UpdateSessionRequest(String resolvedStateTitle, String resolvedStateName,
                                       String resolvedStateValue) {}
}
