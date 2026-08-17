package com.boke.kefusopsediment.service;

import com.boke.kefusopsediment.api.DataSyncDtos.SessionSyncRequest;
import com.boke.kefusopsediment.api.DataSyncDtos.TicketSyncRequest;
import com.boke.kefusopsediment.api.IngestionDtos.BatchResponse;
import com.boke.kefusopsediment.api.IngestionDtos.SessionBatchRequest;
import com.boke.kefusopsediment.api.IngestionDtos.SubSessionDetailRequest;
import com.boke.kefusopsediment.api.IngestionDtos.TicketBatchRequest;
import com.boke.kefusopsediment.integration.udesk.UdeskApiClient;
import com.boke.kefusopsediment.repository.RawSessionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.PageRequest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class DataSyncService {
    private static final DateTimeFormatter UDESK_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int SESSION_PAGE_SIZE = 100;
    private static final int TICKET_PAGE_SIZE = 100;
    private final UdeskApiClient udeskApiClient;
    private final IngestionService ingestionService;
    private final ObjectMapper objectMapper;
    private final RawSessionRepository sessionRepository;

    public DataSyncService(UdeskApiClient udeskApiClient, IngestionService ingestionService,
                           ObjectMapper objectMapper, RawSessionRepository sessionRepository) {
        this.udeskApiClient = udeskApiClient;
        this.ingestionService = ingestionService;
        this.objectMapper = objectMapper;
        this.sessionRepository = sessionRepository;
    }

    public BatchResponse syncSessions(SessionSyncRequest request) {
        validateRange(request.startTime(), request.endTime());
        Long firstBatchId = null;
        int totalCount = 0;
        int successCount = 0;
        int invalidCount = 0;
        int currentPage = 1;
        int totalPages = 1;

        while (currentPage <= totalPages) {
            Map<String, Object> query = new LinkedHashMap<>();
            putTimeRange(query, request);
            query.put("status", "close");
            query.put("page", currentPage);
            query.put("page_size", SESSION_PAGE_SIZE);

            SessionBatchRequest sessions = objectMapper.convertValue(
                    udeskApiClient.fetchSessions(query), SessionBatchRequest.class);
            if (sessions.sessions() == null) {
                throw new IllegalArgumentException("Udesk session response is missing item");
            }

            BatchResponse pageBatch = ingestionService.ingestSessions(key("session-page-" + currentPage), sessions);
            ingestionService.recordExecutionParameters(pageBatch.batchId(), Map.of(
                    "mode", "按时间范围同步会话", "startTime", value(request.startTime()),
                    "endTime", value(request.endTime()), "sourcePage", currentPage));
            if (firstBatchId == null) firstBatchId = pageBatch.batchId();
            totalCount += pageBatch.totalCount();
            successCount += pageBatch.successCount();
            invalidCount += pageBatch.invalidCount();

            for (var session : sessions.sessions()) {
                if (session.sessionId() == null || session.subSessionId() == null) continue;
                boolean alreadyDetermined = sessionRepository
                        .findBySessionIdAndSubSessionId(session.sessionId(), session.subSessionId())
                        .map(stored -> stored.getValidConversation() != null)
                        .orElse(false);
                if (alreadyDetermined) continue;
                JsonNode detail = udeskApiClient.fetchSubSessionDetail(session.subSessionId());
                ingestionService.ingestSubSessionDetail(key("detail"),
                        objectMapper.convertValue(detail, SubSessionDetailRequest.class));
            }

            if (sessions.sessions().isEmpty()) break;
            if (sessions.totalPages() != null) {
                totalPages = Math.max(currentPage, sessions.totalPages());
            } else if (sessions.sessions().size() < SESSION_PAGE_SIZE) {
                break;
            } else {
                totalPages = currentPage + 1;
            }
            currentPage++;
        }

        String status = invalidCount == 0 ? "SUCCESS" : successCount == 0 ? "FAILED" : "PARTIAL_SUCCESS";
        return new BatchResponse(firstBatchId, status, totalCount, successCount, invalidCount, false);
    }

    public BatchResponse syncTickets(TicketSyncRequest request) {
        int startPage = request.startPage() == null ? 1 : request.startPage();
        int endPage = request.endPage() == null ? startPage : request.endPage();
        if (startPage > endPage) {
            throw new IllegalArgumentException("ticket start page must not be greater than end page");
        }
        Long firstBatchId = null;
        int processedCount = 0;
        int successCount = 0;
        int invalidCount = 0;
        for (int page = startPage; page <= endPage; page++) {
            Map<String, Object> query = new LinkedHashMap<>();
            query.put("page", page);
            query.put("per_page", TICKET_PAGE_SIZE);
            TicketBatchRequest tickets = objectMapper.convertValue(
                    udeskApiClient.fetchTickets(query), TicketBatchRequest.class);
            if (tickets.tickets() == null) {
                throw new IllegalArgumentException("Udesk ticket response is missing contents");
            }
            BatchResponse pageBatch = ingestionService.ingestTickets(key("ticket-page-" + page), tickets);
            ingestionService.recordExecutionParameters(pageBatch.batchId(), Map.of(
                    "mode", "按页同步Udesk工单", "startPage", startPage,
                    "endPage", endPage, "sourcePage", page));
            if (firstBatchId == null) firstBatchId = pageBatch.batchId();
            processedCount += pageBatch.totalCount();
            successCount += pageBatch.successCount();
            invalidCount += pageBatch.invalidCount();
            if (tickets.tickets().isEmpty()) break;
        }
        String status = invalidCount == 0 ? "SUCCESS" : successCount == 0 ? "FAILED" : "PARTIAL_SUCCESS";
        return new BatchResponse(firstBatchId, status, processedCount, successCount, invalidCount, false);
    }

    public BatchResponse syncPendingSessions() {
        int processed = 0;
        while (true) {
            var pending = sessionRepository.findByValidConversationIsNullOrderByCreatedAtAsc(PageRequest.of(0, 100));
            if (pending.isEmpty()) break;
            for (var session : pending) {
                JsonNode detail = udeskApiClient.fetchSubSessionDetail(session.getSubSessionId());
                ingestionService.ingestSubSessionDetail(key("pending-detail"),
                        objectMapper.convertValue(detail, SubSessionDetailRequest.class));
                var refreshed = sessionRepository.findById(session.getId()).orElseThrow();
                if (refreshed.getValidConversation() == null) {
                    refreshed.updateConversationValidity(false);
                    sessionRepository.save(refreshed);
                }
                processed++;
            }
        }
        return new BatchResponse(null, "SUCCESS", processed, processed, 0, false);
    }

    private void putTimeRange(Map<String, Object> query, SessionSyncRequest request) {
        if (request.startTime() != null) query.put("start_time", request.startTime().format(UDESK_TIME));
        if (request.endTime() != null) query.put("end_time", request.endTime().format(UDESK_TIME));
    }

    private void validateRange(LocalDateTime start, LocalDateTime end) {
        if (start != null && end != null && (end.isBefore(start) || end.isAfter(start.plusDays(30)))) {
            throw new IllegalArgumentException("session sync time range must be between 0 and 30 days");
        }
    }

    private String value(LocalDateTime value) { return value == null ? "不限" : value.format(UDESK_TIME); }

    private String key(String type) { return "manual-" + type + "-" + UUID.randomUUID(); }
}
