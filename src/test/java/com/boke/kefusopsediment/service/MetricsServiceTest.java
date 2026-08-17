package com.boke.kefusopsediment.service;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MetricsServiceTest {
    @Test
    void overviewUsesUniqueJudgedSessionsForValidRate() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.queryForMap(anyString()))
                .thenReturn(Map.of("totalCount", 6L, "validCount", 3L, "invalidCount", 1L, "pendingCount", 2L))
                .thenReturn(Map.of("totalCount", 0L, "closedCount", 0L, "openCount", 0L, "linkedSessionCount", 0L))
                .thenReturn(Map.of("totalCount", 0L, "linkedSessionCount", 0L, "withDescriptionCount", 0L, "riskTypeCount", 0L))
                .thenReturn(Map.of("sessionCount", 6L, "detailCount", 5L, "twoSidedCount", 4L, "extractedSessionCount", 2L));

        Map<String, Object> overview = new MetricsService(jdbcTemplate).overview();

        assertThat(overview).containsEntry("totalCount", 4L)
                .containsEntry("validCount", 3L)
                .containsEntry("invalidCount", 1L)
                .containsEntry("validRate", 75.0);
    }
}
