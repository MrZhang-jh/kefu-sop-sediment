package com.boke.kefusopsediment.service;

import com.boke.kefusopsediment.api.DataSyncDtos.SessionSyncRequest;
import com.boke.kefusopsediment.api.IngestionDtos.BatchResponse;
import com.boke.kefusopsediment.api.IngestionDtos.SessionBatchRequest;
import com.boke.kefusopsediment.api.IngestionDtos.SessionInput;
import com.boke.kefusopsediment.domain.RawSession;
import com.boke.kefusopsediment.integration.udesk.UdeskApiClient;
import com.boke.kefusopsediment.repository.RawSessionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class DataSyncServiceTest {

    @Test
    void synchronizesEveryReportedSessionPageWithoutClientPagination() {
        UdeskApiClient client = mock(UdeskApiClient.class);
        IngestionService ingestion = mock(IngestionService.class);
        ObjectMapper objectMapper = mock(ObjectMapper.class);
        JsonNode response = mock(JsonNode.class);
        SessionInput session = mock(SessionInput.class);
        SessionBatchRequest first = mock(SessionBatchRequest.class);
        SessionBatchRequest second = mock(SessionBatchRequest.class);

        when(client.fetchSessions(any())).thenReturn(response);
        when(objectMapper.convertValue(response, SessionBatchRequest.class)).thenReturn(first, second);
        when(first.sessions()).thenReturn(List.of(session));
        when(first.totalPages()).thenReturn(2);
        when(second.sessions()).thenReturn(List.of(session));
        when(second.totalPages()).thenReturn(2);
        when(ingestion.ingestSessions(any(), eq(first))).thenReturn(new BatchResponse(11L, "SUCCESS", 1, 1, 0, false));
        when(ingestion.ingestSessions(any(), eq(second))).thenReturn(new BatchResponse(12L, "SUCCESS", 1, 1, 0, false));

        BatchResponse result = new DataSyncService(client, ingestion, objectMapper,
                mock(RawSessionRepository.class)).syncSessions(
                new SessionSyncRequest(LocalDateTime.of(2026, 8, 1, 0, 0), LocalDateTime.of(2026, 8, 2, 0, 0)));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> query = ArgumentCaptor.forClass(Map.class);
        verify(client, times(2)).fetchSessions(query.capture());
        assertThat(query.getAllValues()).extracting(value -> value.get("page")).containsExactly(1, 2);
        assertThat(query.getAllValues()).allSatisfy(value -> assertThat(value.get("page_size")).isEqualTo(100));
        assertThat(result).isEqualTo(new BatchResponse(11L, "SUCCESS", 2, 2, 0, false));
    }

    @Test
    void skipsDetailRequestWhenConversationWasAlreadyDetermined() {
        UdeskApiClient client = mock(UdeskApiClient.class);
        IngestionService ingestion = mock(IngestionService.class);
        ObjectMapper objectMapper = mock(ObjectMapper.class);
        RawSessionRepository sessionRepository = mock(RawSessionRepository.class);
        JsonNode response = mock(JsonNode.class);
        SessionInput input = mock(SessionInput.class);
        SessionBatchRequest page = mock(SessionBatchRequest.class);
        RawSession stored = mock(RawSession.class);

        when(client.fetchSessions(any())).thenReturn(response);
        when(objectMapper.convertValue(response, SessionBatchRequest.class)).thenReturn(page);
        when(page.sessions()).thenReturn(List.of(input));
        when(page.totalPages()).thenReturn(1);
        when(input.sessionId()).thenReturn(1001L);
        when(input.subSessionId()).thenReturn(2001L);
        when(ingestion.ingestSessions(any(), eq(page))).thenReturn(new BatchResponse(21L, "SUCCESS", 1, 1, 0, false));
        when(sessionRepository.findBySessionIdAndSubSessionId(1001L, 2001L)).thenReturn(java.util.Optional.of(stored));
        when(stored.getValidConversation()).thenReturn(true);

        new DataSyncService(client, ingestion, objectMapper, sessionRepository).syncSessions(
                new SessionSyncRequest(LocalDateTime.of(2026, 8, 1, 0, 0), LocalDateTime.of(2026, 8, 2, 0, 0)));

        verify(client, never()).fetchSubSessionDetail(anyLong());
        verify(ingestion, never()).ingestSubSessionDetail(any(), any());
    }
}
