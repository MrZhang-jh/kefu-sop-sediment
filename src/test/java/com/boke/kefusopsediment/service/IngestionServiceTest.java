package com.boke.kefusopsediment.service;

import com.boke.kefusopsediment.api.IngestionDtos.SessionBatchRequest;
import com.boke.kefusopsediment.api.IngestionDtos.SessionInput;
import com.boke.kefusopsediment.domain.RawSession;
import com.boke.kefusopsediment.repository.DataQualityRecordRepository;
import com.boke.kefusopsediment.repository.IngestBatchRepository;
import com.boke.kefusopsediment.repository.RawMessageRepository;
import com.boke.kefusopsediment.repository.RawSessionRepository;
import com.boke.kefusopsediment.repository.RawTicketRepository;
import com.boke.kefusopsediment.repository.SessionTicketLinkRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class IngestionServiceTest {
    @Test
    void convertsFeishuBase36DialogueId() {
        assertThat(IngestionService.parseDialogueId("#h26ssdso")).isEqualTo(Long.parseLong("26ssdso", 36));
        assertThat(IngestionService.parseDialogueId(" #h26ssdso ")).isEqualTo(Long.parseLong("26ssdso", 36));
        assertThat(IngestionService.parseDialogueId("15317427159")).isNull();
        assertThat(IngestionService.parseDialogueId("26ssdso")).isNull();
        assertThat(IngestionService.parseDialogueId("#h@@")).isNull();
    }

    @Test
    void parsesUdeskTimeWithOffset() {
        var time = IngestionService.parseUdeskTime("2021-12-26 14:18:53 +0800");
        assertThat(time.getOffset()).isEqualTo(ZoneOffset.ofHours(8));
        assertThat(time.getYear()).isEqualTo(2021);
    }

    @Test
    void parsesUdeskSessionLocalTime() {
        var time = IngestionService.parseUdeskLocalTime("2026-07-01 13:46:20");
        assertThat(time.getYear()).isEqualTo(2026);
        assertThat(time.getMinute()).isEqualTo(46);
    }

    @Test
    void skipsExistingSessionWithoutUpdatingOrRecordingQualityAgain() {
        IngestBatchRepository batchRepository = mock(IngestBatchRepository.class);
        RawSessionRepository sessionRepository = mock(RawSessionRepository.class);
        DataQualityRecordRepository qualityRepository = mock(DataQualityRecordRepository.class);
        GameProjectAliasService aliasService = mock(GameProjectAliasService.class);
        SessionInput input = mock(SessionInput.class);
        SessionBatchRequest request = mock(SessionBatchRequest.class);
        RawSession existing = mock(RawSession.class);

        when(batchRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(input.sessionId()).thenReturn(1001L);
        when(input.subSessionId()).thenReturn(2001L);
        when(input.ticketIds()).thenReturn(List.of());
        when(request.sessions()).thenReturn(List.of(input));
        when(request.size()).thenReturn(1);
        when(sessionRepository.findBySessionIdAndSubSessionId(1001L, 2001L)).thenReturn(Optional.of(existing));

        var service = new IngestionService(batchRepository, sessionRepository,
                mock(RawMessageRepository.class), mock(RawTicketRepository.class),
                mock(SessionTicketLinkRepository.class), qualityRepository,
                mock(QualityEvaluator.class), mock(ObjectMapper.class),
                mock(ConversationCleaningService.class), aliasService);

        var result = service.ingestSessions("session-page-1", request);

        assertThat(result.totalCount()).isZero();
        assertThat(result.successCount()).isZero();
        verify(sessionRepository, never()).save(any());
        verify(existing, never()).classifyProject(any(), any());
        verify(qualityRepository, never()).save(any());
    }
}
