package com.boke.kefusopsediment.service;

import com.boke.kefusopsediment.api.IngestionDtos.*;
import com.boke.kefusopsediment.domain.*;
import com.boke.kefusopsediment.repository.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.HexFormat;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Map;

@Service
public class IngestionService {
    private static final DateTimeFormatter UDESK_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss Z");
    private final IngestBatchRepository batchRepository;
    private final RawSessionRepository sessionRepository;
    private final RawMessageRepository messageRepository;
    private final RawTicketRepository ticketRepository;
    private final SessionTicketLinkRepository sessionTicketLinkRepository;
    private final DataQualityRecordRepository qualityRepository;
    private final QualityEvaluator qualityEvaluator;
    private final ConversationCleaningService cleaningService;
    private final GameProjectAliasService gameProjectAliasService;
    private final ObjectMapper objectMapper;

    public IngestionService(IngestBatchRepository batchRepository, RawSessionRepository sessionRepository,
                            RawMessageRepository messageRepository, RawTicketRepository ticketRepository,
                            SessionTicketLinkRepository sessionTicketLinkRepository,
                            DataQualityRecordRepository qualityRepository,
                            QualityEvaluator qualityEvaluator, ObjectMapper objectMapper,
                            ConversationCleaningService cleaningService,
                            GameProjectAliasService gameProjectAliasService) {
        this.batchRepository = batchRepository;
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.ticketRepository = ticketRepository;
        this.sessionTicketLinkRepository = sessionTicketLinkRepository;
        this.qualityRepository = qualityRepository;
        this.qualityEvaluator = qualityEvaluator;
        this.cleaningService = cleaningService;
        this.gameProjectAliasService = gameProjectAliasService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public BatchResponse ingestSessions(String idempotencyKey, SessionBatchRequest request) {
        if (request.status() != null && request.status() != 0) {
            throw new IllegalArgumentException("Udesk session response failed: " + request.message());
        }
        if (request.size() != null && request.size() != request.sessions().size()) {
            throw new IllegalArgumentException("Udesk session page size does not match item size");
        }
        IngestBatch existing = findExisting("UDESK", idempotencyKey);
        if (existing != null) return response(existing, true);
        IngestBatch batch = batchRepository.save(new IngestBatch("UDESK", "SESSION", idempotencyKey));
        batch.recordSourcePage(request.size(), request.total(), request.totalPages());
        int valid = 0;
        int invalid = 0;
        Map<String, String> projectMappings = gameProjectAliasService.activeMappings();
        for (SessionInput input : request.sessions()) {
            if (input.sessionId() == null || input.subSessionId() == null) {
                quality(batch, "SESSION", String.valueOf(input.sessionId()), InvalidReason.MISSING_KEY);
                invalid++;
                continue;
            }
            var existingSession = sessionRepository.findBySessionIdAndSubSessionId(input.sessionId(), input.subSessionId());
            RawSession session;
            if (existingSession.isPresent()) {
                session = existingSession.get();
            } else {
                session = createSession(input, batch, projectMappings);
                quality(batch, "SESSION", String.valueOf(input.sessionId()), InvalidReason.NONE);
                valid++;
            }
            for (Long ticketId : input.ticketIds() == null ? List.<Long>of() : input.ticketIds()) {
                if (ticketId != null && !sessionTicketLinkRepository.existsBySessionPkAndUdeskTicketId(session.getId(), ticketId)) {
                    sessionTicketLinkRepository.save(new SessionTicketLink(session.getId(), ticketId, batch.getId()));
                }
            }
        }
        batch.complete(valid + invalid, valid, invalid);
        return response(batch, false);
    }

    @Transactional
    public BatchResponse ingestSubSessionDetail(String idempotencyKey, SubSessionDetailRequest request) {
        if (request.status() != null && request.status() != 0) {
            throw new IllegalArgumentException("Udesk sub-session detail response failed: " + request.message());
        }
        IngestBatch existing = findExisting("UDESK_IM_DETAIL", idempotencyKey);
        if (existing != null) return response(existing, true);
        IngestBatch batch = batchRepository.save(new IngestBatch("UDESK_IM_DETAIL", "IM_LOG", idempotencyKey));
        Map<String, String> projectMappings = gameProjectAliasService.activeMappings();
        java.util.Set<Long> affectedSessions = new LinkedHashSet<>();
        for (SessionInput input : request.sessions()) {
            if (input.sessionId() == null || input.subSessionId() == null) {
                throw new IllegalArgumentException("im_sub_session_log misses session_id or sub_session_id");
            }
            affectedSessions.add(findOrCreateSession(input, batch, projectMappings).getId());
        }
        int valid = 0;
        int invalid = 0;
        int sequence = 0;
        for (ImLogInput log : request.logs()) {
            RawSession session = sessionRepository.findBySessionIdAndSubSessionId(log.sessionId(), log.subSessionId())
                    .orElseThrow(() -> new IllegalArgumentException("IM log references unknown sub-session: "
                    + log.sessionId() + "/" + log.subSessionId()));
            affectedSessions.add(session.getId());
            String sourceMessageId = String.valueOf(log.id());
            ParsedImContent parsed = parseImContent(log.content());
            InvalidReason reason = "message".equals(parsed.type())
                    ? qualityEvaluator.evaluateMessage(log.sender(), parsed.text()) : InvalidReason.NOISE_ONLY;
            String hash = sha256(log.sessionId() + "|" + normalize(parsed.text()));
            if (messageRepository.existsBySourceMessageId(sourceMessageId)
                    || messageRepository.existsByContentHashAndSessionPk(hash, session.getId())) {
                reason = InvalidReason.DUPLICATE;
            } else {
                messageRepository.save(new RawMessage(session.getId(), sourceMessageId, log.sender(), log.userId(),
                        parsed.type(), log.surveyOptionId(), parsed.text(), log.content(),
                        parseUdeskLocalTime(log.createdAt()), sequence++, hash, jsonValue(log)));
            }
            quality(batch, "MESSAGE", sourceMessageId, reason);
            if (reason == InvalidReason.NONE) valid++; else invalid++;
        }
        messageRepository.flush();
        for (Long sessionPk : affectedSessions) {
            RawSession session = sessionRepository.findById(sessionPk).orElseThrow();
            boolean usable = cleaningService.isValidConversation(cleaningService.clean(
                    messageRepository.findAllBySessionPkOrderBySequenceNoAscCreatedAtAsc(sessionPk)));
            session.updateConversationValidity(usable);
        }
        batch.complete(valid + invalid, valid, invalid);
        return response(batch, false);
    }

    @Transactional
    public BatchResponse ingestTickets(String idempotencyKey, TicketBatchRequest request) {
        if (request.status() != null && request.status() != 0) {
            throw new IllegalArgumentException("Udesk ticket response failed: " + request.message());
        }
        if (request.size() != null && request.size() != request.tickets().size()) {
            throw new IllegalArgumentException("Udesk ticket page size does not match contents size");
        }
        IngestBatch existing = findExisting("UDESK_TICKET", idempotencyKey);
        if (existing != null) return response(existing, true);
        IngestBatch batch = batchRepository.save(new IngestBatch("UDESK_TICKET", "TICKET", idempotencyKey));
        batch.recordSourcePage(request.size(), request.total(), request.totalPages());
        int valid = 0;
        int invalid = 0;
        for (TicketInput input : request.tickets()) {
            InvalidReason reason = input.id() == null ? InvalidReason.MISSING_KEY : InvalidReason.NONE;
            if (reason == InvalidReason.NONE) {
                RawTicket snapshot = new RawTicket(input.id(), input.subject(), input.content(), input.contentType(),
                        input.platform(), input.priority(), input.status(), input.user(), input.userEmail(),
                        input.userCellphone(), input.assignee(), input.assigneeId(), input.userGroupId(),
                        input.userGroupName(), json(input.customFields()), parseUdeskTime(input.solvingAt()),
                        input.repliedBy(), parseUdeskTime(input.createdAt()), parseUdeskTime(input.updatedAt()),
                        jsonValue(input), batch.getId());
                RawTicket ticket = ticketRepository.findByUdeskTicketId(input.id()).orElse(null);
                if (ticket == null) {
                    ticketRepository.save(snapshot);
                } else {
                    ticket.refreshFrom(snapshot);
                    ticketRepository.save(ticket);
                }
                valid++;
            } else invalid++;
            quality(batch, "TICKET", String.valueOf(input.id()), reason);
        }
        batch.complete(valid + invalid, valid, invalid);
        return response(batch, false);
    }

    public IngestBatch getBatch(Long id) {
        return batchRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("batch not found: " + id));
    }

    public Page<IngestBatch> getBatches(Pageable pageable) {
        return batchRepository.findByDataTypeNotOrderByCreatedAtDesc("IM_LOG", pageable);
    }

    @Transactional
    public void recordExecutionParameters(Long batchId, Map<String, ?> parameters) {
        IngestBatch batch = batchRepository.findById(batchId)
                .orElseThrow(() -> new IllegalArgumentException("batch not found: " + batchId));
        batch.recordExecutionParameters(jsonValue(parameters));
    }

    private RawSession findOrCreateSession(SessionInput input, IngestBatch batch,
                                           Map<String, String> projectMappings) {
        return sessionRepository.findBySessionIdAndSubSessionId(input.sessionId(), input.subSessionId())
                .map(session -> {
                    session.classifyProject(gameProjectAliasService.resolve(input.robotName(), projectMappings),
                            LocalDateTime.now());
                    return sessionRepository.save(session);
                })
                .orElseGet(() -> createSession(input, batch, projectMappings));
    }

    private RawSession createSession(SessionInput input, IngestBatch batch,
                                     Map<String, String> projectMappings) {
        RawSession session = new RawSession(input.sessionId(), input.subSessionId(),
                        input.noteId(), input.customerId(), input.customerName(), json(input.customerCustomFields()),
                        input.agentId(), input.agentNickName(), parseUdeskLocalTime(input.createdAt()),
                        parseUdeskLocalTime(input.closedAt()), input.respSeconds(), input.avgRespSeconds(),
                        input.queueSeconds(), input.sustainSeconds(), input.surveyVoteId(), input.surveyOptionId(),
                        input.resolvedStateTitle(), input.resolvedStateName(), input.resolvedStateValue(),
                        input.platform(), input.belongQueue(), input.agentMsgNum(), input.customerMsgNum(),
                        input.source(), input.sourceUrl(), parseUdeskLocalTime(input.queueStartTime()),
                        input.conversationsNumToday(), input.agentInviteVoteCount(), input.searchKeyword(),
                        input.customChannel(), input.organizationId(), input.lastResponse(), input.alertNum(),
                        input.alertDesc(), input.ticketNum(), input.ticketNos(), jsonList(input.ticketIds()),
                        input.imWebPluginId(), input.sender(), input.activeGuest(), jsonValue(input.menuNames()),
                        input.transferToAgent(), input.robotId(), input.robotName(), input.closeMethod(),
                        input.robotSessionId(), input.robotSideSessionId(), jsonValue(input.resolvedState()),
                        jsonValue(input.sessionSuspendRecord()), input.wayOfOpenSession(), json(input.webInfo()),
                        jsonValue(input), batch.getId());
        session.classifyProject(gameProjectAliasService.resolve(input.robotName(), projectMappings),
                LocalDateTime.now());
        return sessionRepository.save(session);
    }

    private ParsedImContent parseImContent(String content) {
        try {
            JsonNode root = objectMapper.readTree(content);
            String type = root.path("type").asText("unknown");
            String text = root.path("data").path("content").asText("");
            return new ParsedImContent(type, text);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("invalid Udesk IM content JSON", e);
        }
    }

    private record ParsedImContent(String type, String text) {}

    private IngestBatch findExisting(String source, String key) {
        return batchRepository.findBySourceAndIdempotencyKey(source, key).orElse(null);
    }

    private void quality(IngestBatch batch, String type, String key, InvalidReason reason) {
        qualityRepository.save(new DataQualityRecord(batch.getId(), batch.getSource(), type, key, "INGESTION",
                reason == InvalidReason.NONE ? ValidityStatus.VALID : ValidityStatus.INVALID, reason));
    }

    private BatchResponse response(IngestBatch batch, boolean duplicate) {
        return new BatchResponse(batch.getId(), batch.getStatus().name(), batch.getTotalCount(), batch.getSuccessCount(), batch.getInvalidCount(), duplicate);
    }

    private String json(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload == null ? Map.of() : payload);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("rawPayload is not serializable", e);
        }
    }

    private String jsonList(List<Long> values) {
        try {
            return objectMapper.writeValueAsString(values == null ? List.of() : values);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("list is not serializable", e);
        }
    }

    private String jsonValue(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("value is not serializable", e);
        }
    }

    static LocalDateTime parseUdeskLocalTime(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDateTime.parse(value, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        } catch (DateTimeParseException ignored) {
            try {
                return LocalDateTime.parse(value);
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException("invalid Udesk session time: " + value, e);
            }
        }
    }

    static OffsetDateTime parseUdeskTime(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return OffsetDateTime.parse(value, UDESK_TIME_FORMAT);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("invalid Udesk time: " + value, e);
        }
    }

    private static String normalize(String value) {
        return value == null ? "" : value.replaceAll("\\s+", " ").trim();
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public static Long parseDialogueId(String dialogueId) {
        if (dialogueId == null || !dialogueId.trim().matches("#h[0-9a-zA-Z]+")) return null;
        try {
            return Long.parseLong(dialogueId.trim().substring(2), 36);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
