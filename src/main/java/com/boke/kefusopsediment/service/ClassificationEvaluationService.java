package com.boke.kefusopsediment.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Map;

@Service
public class ClassificationEvaluationService {
    private final JdbcTemplate jdbcTemplate;

    public ClassificationEvaluationService(JdbcTemplate jdbcTemplate) { this.jdbcTemplate = jdbcTemplate; }

    @Transactional
    public Long record(EvaluationInput input) {
        if (input.segmentId() == null) throw new IllegalArgumentException("segmentId must not be null");
        return jdbcTemplate.queryForObject("""
                insert into classification_evaluation(segment_id, predicted_cluster_id, expected_project,
                        expected_category_path, expected_question, correct, reviewer, notes, reviewed_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?) returning id
                """, Long.class, input.segmentId(), input.predictedClusterId(), input.expectedProject(),
                input.expectedCategoryPath(), input.expectedQuestion(), input.correct(), input.reviewer(), input.notes(),
                Timestamp.valueOf(LocalDateTime.now()));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> metrics() {
        return jdbcTemplate.queryForMap("""
                select count(*) as "reviewedCount",
                       count(*) filter (where correct) as "correctCount",
                       case when count(*) = 0 then 0
                            else round(count(*) filter (where correct) * 100.0 / count(*), 2) end as "accuracy"
                from classification_evaluation
                """);
    }

    public record EvaluationInput(Long segmentId, Long predictedClusterId, String expectedProject,
                                  String expectedCategoryPath, String expectedQuestion, boolean correct,
                                  String reviewer, String notes) {}
}
