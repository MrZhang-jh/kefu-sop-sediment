package com.boke.kefusopsediment.service;

import com.boke.kefusopsediment.api.SessionManagementDtos.*;
import com.boke.kefusopsediment.domain.RawMessage;
import com.boke.kefusopsediment.domain.RawSession;
import com.boke.kefusopsediment.repository.RawMessageRepository;
import com.boke.kefusopsediment.repository.RawSessionRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SessionManagementService {
    private final RawSessionRepository sessionRepository;
    private final RawMessageRepository messageRepository;

    public SessionManagementService(RawSessionRepository sessionRepository, RawMessageRepository messageRepository) {
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
    }

    @Transactional(readOnly = true)
    public Page<SessionSummary> list(Pageable pageable, String gameProject, String validity, String keyword) {
        Specification<RawSession> filter = Specification.where(null);
        if (gameProject != null && !gameProject.isBlank()) {
            filter = filter.and((root, query, cb) -> cb.equal(root.get("gameProject"), gameProject.trim()));
        }
        if ("VALID".equalsIgnoreCase(validity)) {
            filter = filter.and((root, query, cb) -> cb.isTrue(root.get("validConversation")));
        } else if ("INVALID".equalsIgnoreCase(validity)) {
            filter = filter.and((root, query, cb) -> cb.isFalse(root.get("validConversation")));
        } else if ("PENDING".equalsIgnoreCase(validity)) {
            filter = filter.and((root, query, cb) -> cb.isNull(root.get("validConversation")));
        }
        if (keyword != null && !keyword.isBlank()) {
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            filter = filter.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("customerName")), pattern),
                    cb.like(cb.lower(root.get("agentNickName")), pattern),
                    cb.like(root.get("sessionId").as(String.class), pattern)));
        }
        return sessionRepository.findAll(filter, pageable).map(this::summary);
    }

    @Transactional(readOnly = true)
    public java.util.List<String> projects() { return sessionRepository.findDistinctGameProjects(); }

    @Transactional(readOnly = true)
    public SessionDetail detail(Long id) {
        RawSession session = get(id);
        return new SessionDetail(summary(session), messageRepository.findAllBySessionPkOrderBySequenceNoAscCreatedAtAsc(id)
                .stream().map(this::message).toList());
    }

    @Transactional
    public SessionSummary update(Long id, UpdateSessionRequest request) {
        RawSession session = get(id);
        session.updateReview(request.resolvedStateTitle(), request.resolvedStateName(), request.resolvedStateValue());
        return summary(session);
    }

    private RawSession get(Long id) {
        return sessionRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("session not found: " + id));
    }

    private SessionSummary summary(RawSession session) {
        java.util.List<RawMessage> messages = messageRepository.findAllBySessionPkOrderBySequenceNoAscCreatedAtAsc(session.getId());
        long messageCount = messages.size();
        String status = session.getClosedAt() == null ? "OPEN" : "CLOSED";
        Boolean validConversation = session.getValidConversation();
        return new SessionSummary(session.getId(), session.getSessionId(), session.getSubSessionId(),
                session.getCustomerName(), session.getAgentNickName(), session.getCreatedAt(), session.getClosedAt(),
                status, session.getPlatform(), session.getGameProject(), session.getProjectClassifiedAt(),
                session.getTicketNum(), session.getTransferToAgent(), messageCount,
                messageCount > 0, validConversation, session.getResolvedStateTitle(), session.getResolvedStateName(),
                session.getResolvedStateValue());
    }

    private MessageView message(RawMessage message) {
        return new MessageView(message.getId(), message.getSourceMessageId(), message.getSender(),
                message.getMessageType(), message.getContent(), message.getCreatedAt(), message.getSequenceNo());
    }
}
