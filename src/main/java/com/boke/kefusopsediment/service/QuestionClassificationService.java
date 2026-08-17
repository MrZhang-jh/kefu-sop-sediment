package com.boke.kefusopsediment.service;

import com.boke.kefusopsediment.config.AiProperties;
import com.boke.kefusopsediment.integration.ai.AiClient;
import com.boke.kefusopsediment.repository.RawMessageRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
public class QuestionClassificationService {
    private final JdbcTemplate jdbcTemplate;
    private final RawMessageRepository messageRepository;
    private final ConversationCleaningService cleaningService;
    private final AiClient aiClient;
    private final AiProperties properties;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;
    private final PromptSettingService promptSettingService;

    public QuestionClassificationService(JdbcTemplate jdbcTemplate, RawMessageRepository messageRepository,
                                         ConversationCleaningService cleaningService, AiClient aiClient, AiProperties properties,
                                         TransactionTemplate transactionTemplate, ObjectMapper objectMapper,
                                         PromptSettingService promptSettingService) {
        this.jdbcTemplate = jdbcTemplate;
        this.messageRepository = messageRepository;
        this.cleaningService = cleaningService;
        this.aiClient = aiClient;
        this.properties = properties;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
        this.promptSettingService = promptSettingService;
    }

    public ClassificationResult classify(int requestedLimit, String gameProject) {
        int limit = Math.min(Math.max(requestedLimit, 1), 100);
        String project = normalizeProject(gameProject);
        Long jobId = jdbcTemplate.queryForObject("""
                insert into classification_job(status, requested_limit, game_project, started_at)
                values ('RUNNING', ?, ?, ?) returning id
                """, Long.class, limit, project, Timestamp.valueOf(LocalDateTime.now()));
        try {
            ClassificationResult result = executeClassification(jobId, limit, project);
            jdbcTemplate.update("""
                    update classification_job
                    set status = 'SUCCESS', project_classified_count = ?, segment_count = ?, cluster_count = ?, completed_at = ?
                    where id = ?
                    """, result.projectClassifiedCount(), result.classifiedCount(), result.newClusterCount(),
                    Timestamp.valueOf(LocalDateTime.now()), jobId);
            return result;
        } catch (RuntimeException exception) {
            String message = exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage();
            jdbcTemplate.update("update classification_job set status = 'FAILED', last_error = ?, completed_at = ? where id = ?",
                    message.substring(0, Math.min(message.length(), 1000)), Timestamp.valueOf(LocalDateTime.now()), jobId);
            throw exception;
        }
    }

    private ClassificationResult executeClassification(Long jobId, int limit, String project) {
        PromptSettingService.PromptSettings prompts = promptSettingService.get();
        int projectClassified = classifyProjects();
        String sessionSql = """
                select s.id from raw_session s
                where s.game_project is not null
                  %s
                  and exists (select 1 from raw_message m where m.session_pk = s.id)
                  and (not exists (select 1 from question_segment q where q.session_pk = s.id)
                       or exists (select 1 from question_segment q where q.session_pk = s.id and q.cleaning_version <> 'cleaning-v4'))
                order by s.created_at asc nulls last limit ?
                """.formatted(project == null ? "" : "and s.game_project = ?");
        while (true) {
            List<Long> sessionIds = project == null
                    ? jdbcTemplate.queryForList(sessionSql, Long.class, limit)
                    : jdbcTemplate.queryForList(sessionSql, Long.class, project, limit);
            if (sessionIds.isEmpty()) break;
            sessionIds.forEach(this::cleanAndPersist);
        }

        String segmentSql = """
                select qs.id, qs.session_pk, qs.cleaned_transcript, qs.validity_status,
                       s.game_project as project_name
                from question_segment qs
                join raw_session s on s.id = qs.session_pk
                where qs.validity_status in ('ELIGIBLE', 'CANDIDATE')
                  and s.valid_conversation is true
                  %s
                  and not exists (select 1 from session_question q where q.segment_id = qs.id)
                order by qs.quality_score desc, qs.created_at asc limit ?
                """.formatted(project == null ? "" : "and s.game_project = ?");
        org.springframework.jdbc.core.RowMapper<SegmentRow> segmentMapper = (rs, row) -> new SegmentRow(rs.getLong("id"), rs.getLong("session_pk"),
                rs.getString("cleaned_transcript"), rs.getString("project_name"),
                rs.getString("validity_status"));
        int classified = 0;
        int created = 0;
        while (true) {
            List<SegmentRow> segments = project == null
                    ? jdbcTemplate.query(segmentSql, segmentMapper, limit)
                    : jdbcTemplate.query(segmentSql, segmentMapper, project, limit);
            if (segments.isEmpty()) break;
            for (SegmentRow segment : segments) {
                String evidence = evidenceContext(segment.sessionPk(), segment.cleanedTranscript());
                String extracted = aiClient.complete(coreQuestionPrompt(prompts.coreQuestionPrompt()),
                        AiPromptTemplates.conversation(evidence));
                float[] embedding = aiClient.embedding(extracted);
                ClusterMatch match = nearest(segment.projectName(), embedding);
                if (match != null && match.similarity() >= properties.similarityThreshold()) {
                    link(segment, match.id(), extracted, embedding, match.similarity(), prompts.version());
                } else {
                    StandardQa generated = generateStandardQa(segment.projectName(), evidence, prompts);
                    createCluster(segment, extracted, generated, embedding, prompts.version());
                    created++;
                }
                classified++;
            }
        }
        return new ClassificationResult(jobId, project, projectClassified, classified, classified, created);
    }

    public String exportMarkdown(String gameProject) {
        String project = normalizeProject(gameProject);
        String sql = """
                select q.project_name, q.category_path, q.standard_question, q.standard_answer,
                       q.status, q.session_count, s.session_id
                from question_cluster q
                join raw_session s on s.id = q.representative_session_pk
                %s
                order by q.project_name, q.category_path, q.session_count desc, q.id
                """.formatted(project == null ? "" : "where q.project_name = ?");
        List<MarkdownQuestion> questions = project == null
                ? jdbcTemplate.query(sql, markdownQuestionMapper())
                : jdbcTemplate.query(sql, markdownQuestionMapper(), project);
        StringBuilder markdown = new StringBuilder("# 客服 SOP 问题库\n\n")
                .append("导出日期：").append(LocalDate.now()).append("  \n")
                .append("范围：").append(project == null ? "全部项目" : markdownInline(project)).append("\n\n");
        String currentProject = null;
        String currentCategory = null;
        for (MarkdownQuestion question : questions) {
            if (!question.projectName().equals(currentProject)) {
                currentProject = question.projectName();
                currentCategory = null;
                markdown.append("## ").append(markdownHeading(currentProject)).append("\n\n");
            }
            if (!question.categoryPath().equals(currentCategory)) {
                currentCategory = question.categoryPath();
                markdown.append("### ").append(markdownHeading(currentCategory)).append("\n\n");
            }
            markdown.append("#### ").append(markdownHeading(question.standardQuestion())).append("\n\n")
                    .append(question.standardAnswer()).append("\n\n")
                    .append("- 状态：").append("NEEDS_REVIEW".equals(question.status()) ? "待人工补充" : "候选问答").append("\n")
                    .append("- 关联会话：").append(question.sessionCount()).append(" 条\n")
                    .append("- 代表会话：").append(question.representativeSessionId()).append("\n\n");
        }
        if (questions.isEmpty()) markdown.append("当前范围暂无已整理问题。\n");
        return markdown.toString();
    }

    private org.springframework.jdbc.core.RowMapper<MarkdownQuestion> markdownQuestionMapper() {
        return (rs, row) -> new MarkdownQuestion(rs.getString("project_name"), rs.getString("category_path"),
                rs.getString("standard_question"), rs.getString("standard_answer"), rs.getString("status"),
                rs.getInt("session_count"), rs.getLong("session_id"));
    }

    private String normalizeProject(String project) {
        return project == null || project.isBlank() ? null : project.trim();
    }

    private String markdownHeading(String value) {
        return markdownInline(value).replace("#", "\\#");
    }

    private String markdownInline(String value) {
        return value == null ? "-" : value.replace('\r', ' ').replace('\n', ' ').trim();
    }

    private int classifyProjects() {
        return jdbcTemplate.update("""
                update raw_session s
                set game_project = coalesce(
                        (select a.standard_name from game_project_alias a
                         where a.enabled and lower(a.alias_name) = lower(trim(s.robot_name)) limit 1),
                        nullif(trim(s.robot_name), ''), '未知项目'),
                    project_classified_at = ?
                where s.project_classified_at is null
                """, Timestamp.valueOf(LocalDateTime.now()));
    }

    public QuestionPage list(int page, int size, String gameProject) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);
        String project = gameProject == null || gameProject.isBlank() ? null : gameProject.trim();
        Long total = project == null
                ? jdbcTemplate.queryForObject("select count(*) from question_cluster", Long.class)
                : jdbcTemplate.queryForObject("select count(*) from question_cluster where project_name = ?", Long.class, project);
        String sql = """
                select q.id, q.project_name, q.category_path, q.standard_question, q.standard_answer, q.status, q.session_count,
                       q.representative_session_pk, s.session_id, s.customer_name, q.updated_at
                from question_cluster q join raw_session s on s.id = q.representative_session_pk
                %s
                order by q.project_name, q.category_path, q.session_count desc, q.updated_at desc limit ? offset ?
                """.formatted(project == null ? "" : "where q.project_name = ?");
        org.springframework.jdbc.core.RowMapper<QuestionView> mapper = (rs, row) -> new QuestionView(rs.getLong("id"), rs.getString("project_name"),
                rs.getString("category_path"), rs.getString("standard_question"),
                rs.getString("standard_answer"), rs.getString("status"), rs.getInt("session_count"),
                rs.getLong("representative_session_pk"), rs.getLong("session_id"),
                rs.getString("customer_name"), rs.getTimestamp("updated_at").toLocalDateTime());
        List<QuestionView> content = project == null
                ? jdbcTemplate.query(sql, mapper, safeSize, safePage * safeSize)
                : jdbcTemplate.query(sql, mapper, project, safeSize, safePage * safeSize);
        long count = total == null ? 0 : total;
        return new QuestionPage(content, safePage, safeSize, count, (count + safeSize - 1) / safeSize);
    }

    public List<String> projects() {
        return jdbcTemplate.queryForList("select distinct project_name from question_cluster order by project_name", String.class);
    }

    public List<ClassificationJobView> jobs(int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 100);
        return jdbcTemplate.query("""
                select id, status, requested_limit, project_classified_count, segment_count, cluster_count,
                       started_at, completed_at, last_error
                from classification_job order by started_at desc limit ?
                """, (rs, row) -> new ClassificationJobView(rs.getLong("id"), rs.getString("status"),
                rs.getInt("requested_limit"), rs.getInt("project_classified_count"), rs.getInt("segment_count"),
                rs.getInt("cluster_count"), rs.getTimestamp("started_at").toLocalDateTime(),
                rs.getTimestamp("completed_at") == null ? null : rs.getTimestamp("completed_at").toLocalDateTime(),
                rs.getString("last_error")), safeLimit);
    }

    public QuestionDetail detail(Long id, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);
        QuestionView question = jdbcTemplate.query("""
                select q.id, q.project_name, q.category_path, q.standard_question, q.standard_answer, q.status, q.session_count,
                       q.representative_session_pk, s.session_id, s.customer_name, q.updated_at
                from question_cluster q join raw_session s on s.id = q.representative_session_pk
                where q.id = ?
                """, (rs, row) -> new QuestionView(rs.getLong("id"), rs.getString("project_name"),
                rs.getString("category_path"), rs.getString("standard_question"),
                rs.getString("standard_answer"), rs.getString("status"), rs.getInt("session_count"),
                rs.getLong("representative_session_pk"), rs.getLong("session_id"),
                rs.getString("customer_name"), rs.getTimestamp("updated_at").toLocalDateTime()), id)
                .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("question not found: " + id));
        Long total = jdbcTemplate.queryForObject(
                "select count(distinct session_pk) from session_question where cluster_id = ?", Long.class, id);
        List<QuestionSessionView> sessions = jdbcTemplate.query("""
                select s.id, s.session_id, s.sub_session_id, s.customer_name, s.agent_nick_name,
                       s.created_at, s.closed_at, count(distinct m.id) as message_count,
                       string_agg(distinct sq.extracted_question, '；') as extracted_question,
                       max(sq.similarity) as similarity,
                       case when s.id = q.representative_session_pk then true else false end as representative
                from session_question sq
                join question_cluster q on q.id = sq.cluster_id
                join raw_session s on s.id = sq.session_pk
                left join raw_message m on m.session_pk = s.id
                where sq.cluster_id = ?
                group by s.id, q.representative_session_pk
                order by representative desc, similarity desc, s.created_at desc nulls last
                limit ? offset ?
                """, (rs, row) -> new QuestionSessionView(rs.getLong("id"), rs.getLong("session_id"),
                rs.getLong("sub_session_id"), rs.getString("customer_name"), rs.getString("agent_nick_name"),
                rs.getTimestamp("created_at") == null ? null : rs.getTimestamp("created_at").toLocalDateTime(),
                rs.getTimestamp("closed_at") == null ? null : rs.getTimestamp("closed_at").toLocalDateTime(),
                rs.getLong("message_count"), rs.getString("extracted_question"),
                rs.getDouble("similarity"), rs.getBoolean("representative")), id, safeSize, safePage * safeSize);
        long count = total == null ? 0 : total;
        return new QuestionDetail(question, sessions, safePage, safeSize, count,
                (count + safeSize - 1) / safeSize);
    }

    private void cleanAndPersist(Long sessionPk) {
        List<ConversationCleaningService.CleanedSegment> segments = cleaningService.clean(
                messageRepository.findAllBySessionPkOrderBySequenceNoAscCreatedAtAsc(sessionPk));
        transactionTemplate.executeWithoutResult(status -> {
            segments.forEach(segment -> jdbcTemplate.update("""
                insert into question_segment(session_pk, segment_no, customer_text, agent_text, cleaned_transcript,
                                             quality_score, validity_status, invalid_reason, knowledge_gap,
                                             cleaning_version, source_message_ids, created_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, cast(? as jsonb), ?)
                on conflict (session_pk, segment_no) do update set
                    customer_text = excluded.customer_text,
                    agent_text = excluded.agent_text,
                    cleaned_transcript = excluded.cleaned_transcript,
                    quality_score = excluded.quality_score,
                    validity_status = excluded.validity_status,
                    invalid_reason = excluded.invalid_reason,
                    knowledge_gap = excluded.knowledge_gap,
                    cleaning_version = excluded.cleaning_version,
                    source_message_ids = excluded.source_message_ids
                """, sessionPk, segment.segmentNo(), segment.customerText(), segment.agentText(),
                segment.cleanedTranscript(), segment.qualityScore(), segment.validityStatus(),
                segment.invalidReason(), segment.knowledgeGap(), segment.cleaningVersion(),
                json(segment.sourceMessageIds()), Timestamp.valueOf(LocalDateTime.now())));
            jdbcTemplate.update("""
                    update question_segment
                    set validity_status = 'INVALID', invalid_reason = 'CLEANING_OBSOLETE',
                        knowledge_gap = false, cleaning_version = ?
                    where session_pk = ? and cleaning_version <> ?
                    """, ConversationCleaningService.CLEANING_VERSION, sessionPk,
                    ConversationCleaningService.CLEANING_VERSION);
            List<Long> affectedClusters = jdbcTemplate.queryForList("""
                    select distinct sq.cluster_id
                    from session_question sq
                    join question_segment qs on qs.id = sq.segment_id
                    where qs.session_pk = ? and qs.validity_status not in ('ELIGIBLE', 'CANDIDATE')
                    """, Long.class, sessionPk);
            jdbcTemplate.update("""
                    delete from session_question sq using question_segment qs
                    where sq.segment_id = qs.id and qs.session_pk = ?
                      and qs.validity_status not in ('ELIGIBLE', 'CANDIDATE')
                    """, sessionPk);
            for (Long clusterId : affectedClusters) {
                Integer remaining = jdbcTemplate.queryForObject(
                        "select count(distinct session_pk) from session_question where cluster_id = ?",
                        Integer.class, clusterId);
                if (remaining == null || remaining == 0) {
                    jdbcTemplate.update("delete from question_cluster where id = ?", clusterId);
                } else {
                    jdbcTemplate.update("""
                            update question_cluster q
                            set session_count = ?,
                                representative_session_pk = case
                                  when exists (select 1 from session_question sq
                                               where sq.cluster_id = q.id
                                                 and sq.session_pk = q.representative_session_pk)
                                  then q.representative_session_pk
                                  else (select min(sq.session_pk) from session_question sq where sq.cluster_id = q.id)
                                end,
                                updated_at = ?
                            where q.id = ?
                            """, remaining, Timestamp.valueOf(LocalDateTime.now()), clusterId);
                }
            }
        });
        boolean valid = cleaningService.isValidConversation(segments);
        jdbcTemplate.update("update raw_session set valid_conversation = ? where id = ?", valid, sessionPk);
    }

    private String evidenceContext(Long sessionPk, String conversation) {
        ServiceNoteEvidence note = jdbcTemplate.queryForObject("""
                select note_id, resolved_state_title, resolved_state_name, resolved_state_value
                from raw_session where id = ?
                """, (rs, row) -> new ServiceNoteEvidence(rs.getObject("note_id", Long.class),
                rs.getString("resolved_state_title"), rs.getString("resolved_state_name"),
                rs.getString("resolved_state_value")), sessionPk);
        List<TicketEvidence> tickets = jdbcTemplate.query("""
                select t.udesk_ticket_id, t.subject, t.content, t.status, t.user_group_name, t.replied_by
                from session_ticket_link l
                join raw_ticket t on t.udesk_ticket_id = l.udesk_ticket_id
                where l.session_pk = ?
                  and l.association_status = 'STRONG'
                  and l.confidence_score >= 90
                  and l.verified is not false
                order by t.udesk_ticket_id
                """, (rs, row) -> new TicketEvidence(rs.getLong("udesk_ticket_id"), rs.getString("subject"),
                rs.getString("content"), rs.getString("status"), rs.getString("user_group_name"),
                rs.getString("replied_by")), sessionPk);
        StringBuilder evidence = new StringBuilder("【会话】\n").append(conversation)
                .append("\n\n【关联工单】\n");
        if (tickets.isEmpty()) {
            evidence.append("未关联工单");
        } else {
            for (TicketEvidence ticket : tickets) {
                evidence.append("工单 ").append(ticket.id())
                        .append("｜标题：").append(orMissing(ticket.subject()))
                        .append("｜内容：").append(orMissing(ticket.content()))
                        .append("｜状态：").append(orMissing(ticket.status()))
                        .append("｜受理组：").append(orMissing(ticket.userGroupName()))
                        .append("｜最后回复人：").append(orMissing(ticket.repliedBy())).append('\n');
            }
        }
        evidence.append("\n【服务小记】\n")
                .append("小记ID：").append(note == null || note.noteId() == null ? "未提供" : note.noteId())
                .append("｜状态标题：").append(orMissing(note == null ? null : note.title()))
                .append("｜状态名称：").append(orMissing(note == null ? null : note.name()))
                .append("｜处理结果：").append(orMissing(note == null ? null : note.value()));
        return evidence.toString();
    }

    private String orMissing(String value) {
        return value == null || value.isBlank() ? "未提供" : value.trim();
    }

    public QuestionView updateQuestion(Long id, UpdateQuestionCommand command) {
        QuestionView current = question(id);
        String categoryPath = command.categoryPath() == null ? "" : command.categoryPath().trim();
        String standardQuestion = command.standardQuestion() == null ? "" : command.standardQuestion().trim();
        String standardAnswer = command.standardAnswer() == null ? "" : command.standardAnswer().trim();
        if (categoryPath.isBlank() || standardQuestion.isBlank() || standardAnswer.isBlank()) {
            throw new IllegalArgumentException("分类路径、标准问题和标准答案均不能为空");
        }
        String projectPrefix = current.projectName() + "/";
        if (!categoryPath.startsWith(projectPrefix)) {
            throw new IllegalArgumentException("分类路径必须以当前游戏项目“" + projectPrefix + "”开头");
        }
        jdbcTemplate.update("""
                update question_cluster
                set category_path = ?, standard_question = ?, standard_answer = ?,
                    status = ?, updated_at = ?
                where id = ?
                """, categoryPath, standardQuestion, standardAnswer,
                "需人工补充".equals(standardAnswer) ? "NEEDS_REVIEW" : "CANDIDATE",
                Timestamp.valueOf(LocalDateTime.now()), id);
        return question(id);
    }

    private QuestionView question(Long id) {
        return jdbcTemplate.query("""
                select q.id, q.project_name, q.category_path, q.standard_question, q.standard_answer, q.status, q.session_count,
                       q.representative_session_pk, s.session_id, s.customer_name, q.updated_at
                from question_cluster q join raw_session s on s.id = q.representative_session_pk
                where q.id = ?
                """, (rs, row) -> new QuestionView(rs.getLong("id"), rs.getString("project_name"),
                rs.getString("category_path"), rs.getString("standard_question"), rs.getString("standard_answer"),
                rs.getString("status"), rs.getInt("session_count"), rs.getLong("representative_session_pk"),
                rs.getLong("session_id"), rs.getString("customer_name"),
                rs.getTimestamp("updated_at").toLocalDateTime()), id).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("question not found: " + id));
    }

    private ClusterMatch nearest(String projectName, float[] embedding) {
        List<ClusterMatch> matches = jdbcTemplate.query("""
                select id, 1 - (embedding <=> cast(? as vector)) as similarity
                from question_cluster
                where project_name = ?
                order by embedding <=> cast(? as vector) limit 1
                """, (rs, row) -> new ClusterMatch(rs.getLong("id"), rs.getDouble("similarity")),
                vector(embedding), projectName, vector(embedding));
        return matches.isEmpty() ? null : matches.get(0);
    }

    private void link(SegmentRow segment, Long clusterId, String extracted, float[] embedding, double similarity,
                      String promptVersion) {
        transactionTemplate.executeWithoutResult(status -> {
            Integer existing = jdbcTemplate.queryForObject(
                    "select count(*) from session_question where session_pk = ? and cluster_id = ?",
                    Integer.class, segment.sessionPk(), clusterId);
            jdbcTemplate.update("insert into session_question(session_pk, cluster_id, segment_id, extracted_question, embedding, similarity, prompt_version, embedding_model, classification_confidence, created_at) values (?, ?, ?, ?, cast(? as vector), ?, ?, ?, ?, ?)",
                    segment.sessionPk(), clusterId, segment.id(), extracted, vector(embedding), similarity,
                    promptVersion, properties.embeddingModel(), similarity,
                    Timestamp.valueOf(LocalDateTime.now()));
            if (existing == null || existing == 0) {
                jdbcTemplate.update("update question_cluster set session_count = session_count + 1, updated_at = ? where id = ?",
                        Timestamp.valueOf(LocalDateTime.now()), clusterId);
            }
        });
    }

    private void createCluster(SegmentRow segment, String extracted, StandardQa generated, float[] embedding,
                               String promptVersion) {
        transactionTemplate.executeWithoutResult(status -> {
            LocalDateTime now = LocalDateTime.now();
            Long clusterId = jdbcTemplate.queryForObject("""
                    insert into question_cluster(project_name, category_path, standard_question, standard_answer,
                                                 representative_session_pk, embedding, status, session_count,
                                                 prompt_version, embedding_model, created_at, updated_at)
                    values (?, ?, ?, ?, ?, cast(? as vector), ?, 1, ?, ?, ?, ?) returning id
                    """, Long.class, segment.projectName(), categoryPath(segment.projectName(), generated.categoryLevels()),
                    generated.question(), generated.answer(), segment.sessionPk(), vector(embedding),
                    segment.knowledgeGap() ? "NEEDS_REVIEW" : "CANDIDATE",
                    promptVersion, properties.embeddingModel(),
                    Timestamp.valueOf(now), Timestamp.valueOf(now));
            jdbcTemplate.update("insert into session_question(session_pk, cluster_id, segment_id, extracted_question, embedding, similarity, prompt_version, embedding_model, classification_confidence, created_at) values (?, ?, ?, ?, cast(? as vector), 1, ?, ?, 1, ?)",
                    segment.sessionPk(), clusterId, segment.id(), extracted, vector(embedding),
                    promptVersion, properties.embeddingModel(), Timestamp.valueOf(now));
        });
    }

    private String required(JsonNode node, String field) {
        String value = node.path(field).asText().trim();
        if (value.isBlank()) throw new IllegalStateException("LLM 返回缺少字段：" + field);
        return value;
    }

    private StandardQa generateStandardQa(String projectName, String conversation,
                                          PromptSettingService.PromptSettings prompts) {
        String userPrompt = AiPromptTemplates.conversation(projectName, conversation);
        try {
            return parseStandardQa(aiClient.complete(standardQaPrompt(prompts.standardQaPrompt()), userPrompt));
        } catch (IllegalStateException invalidFirstResponse) {
            try {
                return parseStandardQa(aiClient.complete(prompts.retryPrompt(), userPrompt));
            } catch (IllegalStateException invalidRetryResponse) {
                invalidRetryResponse.addSuppressed(invalidFirstResponse);
                throw invalidRetryResponse;
            }
        }
    }

    private String coreQuestionPrompt(String configuredPrompt) {
        return configuredPrompt + "\n\n固定质量规则：只提取客户可复用的业务问题；忽略寒暄、催促、情绪表达、联系方式、订单号和客服内部动作。"
                + "输出应包含业务对象与具体异常或诉求，不得把‘已反馈’‘请稍等’‘转交处理’作为问题。只输出一个标准化问题文本。";
    }

    private String standardQaPrompt(String configuredPrompt) {
        return configuredPrompt + "\n\n固定证据规则：答案只能来自会话中的明确客服答复、强关联工单和已填写的服务小记。"
                + "‘未关联工单’‘未提供’不属于答案；只有反馈、转交、等待且没有解决步骤或结论时，standardAnswer 必须为‘需人工补充’。"
                + "禁止根据常识补写处理方式。";
    }

    private StandardQa parseStandardQa(String content) {
        JsonNode generated = aiClient.json(content);
        JsonNode levelsNode = generated.path("categoryLevels");
        if (!levelsNode.isArray() || levelsNode.isEmpty()) {
            throw new IllegalStateException("LLM 返回缺少字段：categoryLevels");
        }
        List<String> levels = new ArrayList<>();
        levelsNode.forEach(node -> {
            String level = node.asText().trim().replace("/", "");
            if (!level.isBlank() && levels.size() < 3) levels.add(level);
        });
        if (levels.isEmpty()) throw new IllegalStateException("LLM 返回字段为空：categoryLevels");
        return new StandardQa(required(generated, "standardQuestion"), required(generated, "standardAnswer"), levels);
    }

    private String categoryPath(String projectName, List<String> categoryLevels) {
        return projectName.replace("/", "") + "/" + String.join("/", categoryLevels);
    }

    private String vector(float[] values) {
        StringBuilder result = new StringBuilder("[");
        for (int i = 0; i < values.length; i++) {
            if (i > 0) result.append(',');
            result.append(values[i]);
        }
        return result.append(']').toString();
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("failed to serialize cleaning metadata", exception);
        }
    }

    private record ClusterMatch(Long id, double similarity) {}
    private record SegmentRow(Long id, Long sessionPk, String cleanedTranscript, String projectName,
                              String validityStatus) {
        boolean knowledgeGap() { return "KNOWLEDGE_GAP".equals(validityStatus); }
    }
    private record StandardQa(String question, String answer, List<String> categoryLevels) {}
    private record ServiceNoteEvidence(Long noteId, String title, String name, String value) {}
    private record TicketEvidence(Long id, String subject, String content, String status,
                                  String userGroupName, String repliedBy) {}
    private record MarkdownQuestion(String projectName, String categoryPath, String standardQuestion,
                                    String standardAnswer, String status, int sessionCount,
                                    Long representativeSessionId) {}
    public record ClassificationResult(Long jobId, String gameProject, int projectClassifiedCount, int pendingCount,
                                       int classifiedCount, int newClusterCount) {}
    public record ClassificationJobView(Long id, String status, int requestedLimit, int projectClassifiedCount,
                                        int segmentCount, int clusterCount, LocalDateTime startedAt,
                                        LocalDateTime completedAt, String lastError) {}
    public record QuestionView(Long id, String projectName, String categoryPath,
                               String standardQuestion, String standardAnswer, String status,
                               int sessionCount, Long representativeSessionPk, Long representativeSessionId,
                               String representativeCustomer, LocalDateTime updatedAt) {}
    public record QuestionPage(List<QuestionView> content, int page, int size, long totalElements, long totalPages) {}
    public record QuestionSessionView(Long id, Long sessionId, Long subSessionId, String customerName,
                                      String agentNickName, LocalDateTime createdAt, LocalDateTime closedAt,
                                      long messageCount, String extractedQuestion, double similarity,
                                      boolean representative) {}
    public record QuestionDetail(QuestionView question, List<QuestionSessionView> sessions, int page, int size,
                                 long totalElements, long totalPages) {}
    public record UpdateQuestionCommand(String categoryPath, String standardQuestion, String standardAnswer) {}
}
