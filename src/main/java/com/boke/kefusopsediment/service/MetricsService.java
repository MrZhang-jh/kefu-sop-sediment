package com.boke.kefusopsediment.service;

import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class MetricsService {
    private final JdbcTemplate jdbcTemplate;
    public MetricsService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Map<String, Object> overview() {
        Map<String, Object> sources = sourceOverview();
        Map<String, Object> sessions = castMap(sources.get("sessions"));
        long valid = number(sessions.get("validCount"));
        long invalid = number(sessions.get("invalidCount"));
        long total = valid + invalid;
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalCount", total);
        result.put("validCount", valid);
        result.put("invalidCount", invalid);
        result.put("validRate", total == 0 ? 0 : Math.round(valid * 10000.0 / total) / 100.0);
        result.put("quality", sessionQuality(valid));
        result.put("sources", sources);
        return result;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> castMap(Object value) {
        return (Map<String, Object>) value;
    }

    private long number(Object value) {
        return value instanceof Number number ? number.longValue() : 0;
    }

    private double rate(long numerator, long denominator) {
        return denominator == 0 ? 0 : Math.round(numerator * 10000.0 / denominator) / 100.0;
    }

    private Map<String, Object> sessionQuality(long validSessions) {
        Map<String, Object> counts = jdbcTemplate.queryForMap("""
                select count(*) as "sessionCount",
                       count(*) filter (where exists
                           (select 1 from raw_message m where m.session_pk = s.id)) as "detailCount",
                       count(*) filter (where exists
                           (select 1 from raw_message m where m.session_pk = s.id and lower(m.sender) = 'customer')
                           and exists (select 1 from raw_message m where m.session_pk = s.id and lower(m.sender) = 'agent')) as "twoSidedCount",
                       count(*) filter (where exists
                           (select 1 from question_segment q where q.session_pk = s.id
                            and q.validity_status in ('ELIGIBLE', 'CANDIDATE'))) as "extractedSessionCount"
                from raw_session s
                """);
        long sessions = number(counts.get("sessionCount"));
        long details = number(counts.get("detailCount"));
        long twoSided = number(counts.get("twoSidedCount"));
        long extracted = number(counts.get("extractedSessionCount"));
        return Map.of(
                "detailSyncRate", rate(details, sessions),
                "twoSidedRate", rate(twoSided, details),
                "questionExtractionRate", rate(extracted, validSessions),
                "detailCount", details,
                "twoSidedCount", twoSided,
                "extractedSessionCount", extracted);
    }

    private Map<String, Object> sourceOverview() {
        Map<String, Object> sessions = jdbcTemplate.queryForMap("""
                select count(*) as "totalCount",
                       count(*) filter (where valid_conversation is true) as "validCount",
                       count(*) filter (where valid_conversation is false) as "invalidCount",
                       count(*) filter (where valid_conversation is null) as "pendingCount"
                from raw_session s
                """);
        Map<String, Object> udeskTickets = jdbcTemplate.queryForMap("""
                select count(*) as "totalCount",
                       count(*) filter (where lower(status) = 'closed') as "closedCount",
                       count(*) filter (where lower(status) <> 'closed' or status is null) as "openCount",
                       count(*) filter (where exists (
                           select 1 from session_ticket_link l where l.udesk_ticket_id = t.udesk_ticket_id
                           and l.association_status = 'STRONG' and l.confidence_score >= 90 and l.verified is not false
                       )) as "linkedSessionCount"
                from raw_ticket t
                """);
        Map<String, Object> feishuTickets = jdbcTemplate.queryForMap("""
                select count(*) as "totalCount",
                       count(*) filter (where session_id is not null and exists
                           (select 1 from raw_session s where s.session_id = f.session_id)) as "linkedSessionCount",
                       count(*) filter (where risk_description is not null and trim(risk_description) <> '') as "withDescriptionCount",
                       count(distinct risk_type) filter (where risk_type is not null and trim(risk_type) <> '') as "riskTypeCount"
                from feishu_report f
                """);
        return Map.of("sessions", sessions, "udeskTickets", udeskTickets, "feishuTickets", feishuTickets);
    }

    public Map<String, Object> cleaningOverview() {
        return jdbcTemplate.queryForMap("""
                select count(*) as "totalCount",
                       count(*) filter (where validity_status = 'ELIGIBLE') as "eligibleCount",
                       count(*) filter (where validity_status = 'CANDIDATE') as "candidateCount",
                       count(*) filter (where validity_status = 'KNOWLEDGE_GAP') as "knowledgeGapCount",
                       count(*) filter (where validity_status = 'INVALID') as "invalidCount",
                       coalesce(round(avg(quality_score), 1), 0) as "averageScore"
                from question_segment
                """);
    }

    public Map<String, Object> questionOverview() {
        Map<String, Object> summary = jdbcTemplate.queryForMap("""
                select count(distinct q.id) as "totalQuestions",
                       count(distinct q.id) filter (where q.status <> 'NEEDS_REVIEW' and q.standard_answer <> '需人工补充') as "effectiveQuestions",
                       count(distinct q.id) filter (where q.status = 'NEEDS_REVIEW' or q.standard_answer = '需人工补充') as "pendingQuestions",
                       count(distinct sq.session_pk) as "coveredSessions",
                       count(distinct q.project_name) as "projectCount",
                       case when count(distinct q.id) = 0 then 0 else round(count(distinct q.id) filter
                           (where q.status <> 'NEEDS_REVIEW' and q.standard_answer <> '需人工补充') * 100.0 / count(distinct q.id), 2) end as "effectiveRate"
                from question_cluster q left join session_question sq on sq.cluster_id = q.id
                """);
        List<Map<String, Object>> projects = jdbcTemplate.queryForList("""
                select q.project_name as "projectName", count(distinct q.id) as "totalQuestions",
                       count(distinct q.id) filter (where q.status <> 'NEEDS_REVIEW' and q.standard_answer <> '需人工补充') as "effectiveQuestions",
                       count(distinct q.id) filter (where q.status = 'NEEDS_REVIEW' or q.standard_answer = '需人工补充') as "pendingQuestions",
                       count(distinct q.category_path) as "categoryCount", count(distinct sq.session_pk) as "coveredSessions",
                       case when count(distinct q.id) = 0 then 0 else round(count(distinct q.id) filter
                           (where q.status <> 'NEEDS_REVIEW' and q.standard_answer <> '需人工补充') * 100.0 / count(distinct q.id), 2) end as "effectiveRate"
                from question_cluster q left join session_question sq on sq.cluster_id = q.id
                group by q.project_name order by count(distinct q.id) desc, q.project_name
                """);
        return Map.of("summary", summary, "projects", projects);
    }

}
