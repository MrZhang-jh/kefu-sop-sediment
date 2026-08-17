package com.boke.kefusopsediment.service;

import com.boke.kefusopsediment.domain.IngestBatch;
import com.boke.kefusopsediment.integration.feishu.FeishuBaseClient;
import com.boke.kefusopsediment.repository.IngestBatchRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.sql.Timestamp;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class FeishuBaseService {
    private final JdbcTemplate jdbcTemplate;
    private final FeishuBaseClient client;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final IngestBatchRepository batchRepository;

    public FeishuBaseService(JdbcTemplate jdbcTemplate, FeishuBaseClient client, ObjectMapper objectMapper,
                             TransactionTemplate transactionTemplate, IngestBatchRepository batchRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.client = client;
        this.objectMapper = objectMapper;
        this.transactionTemplate = transactionTemplate;
        this.batchRepository = batchRepository;
    }

    public SourceView addAndSync(String url) {
        IngestBatch batch = newBatch("feishu-base-import");
        batch.recordExecutionParameters(objectMapper.createObjectNode()
                .put("mode", "接入并同步飞书多维表格").put("sourceUrl", url).toString());
        batchRepository.save(batch);
        try {
            ResolvedBase resolved = resolve(url);
            String token = client.tenantToken();
            String appToken = resolved.appToken();
            if (resolved.wikiToken() != null) {
                JsonNode node = client.get("/open-apis/wiki/v2/spaces/get_node?token=" + encode(resolved.wikiToken()), token);
                if (!"bitable".equals(node.path("data").path("node").path("obj_type").asText())) {
                    throw new IllegalArgumentException("该飞书知识库链接不是多维表格");
                }
                appToken = node.path("data").path("node").path("obj_token").asText();
            }
            BaseMetadata metadata = metadata(appToken, resolved.tableId(), token);
            Long sourceId = upsertSource(url, appToken, metadata.tableId(), metadata.baseName(), metadata.tableName());
            sync(sourceId, appToken, metadata.tableId(), token, batch);
            return get(sourceId);
        } catch (RuntimeException exception) {
            failPendingBatch(batch);
            throw exception;
        }
    }

    public SourceView sync(Long id) {
        IngestBatch batch = newBatch("feishu-base-sync-" + id);
        batch.recordExecutionParameters(objectMapper.createObjectNode()
                .put("mode", "重新同步飞书多维表格").put("sourceId", id).toString());
        batchRepository.save(batch);
        try {
            SourceKey source = jdbcTemplate.query("select app_token, table_id from feishu_base_source where id = ?",
                    (rs, row) -> new SourceKey(rs.getString(1), rs.getString(2)), id).stream().findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("飞书多维表格不存在"));
            String token = client.tenantToken();
            BaseMetadata metadata = metadata(source.appToken(), source.tableId(), token);
            jdbcTemplate.update("update feishu_base_source set base_name=?, table_name=?, updated_at=? where id=?",
                    metadata.baseName(), metadata.tableName(), now(), id);
            sync(id, source.appToken(), source.tableId(), token, batch);
            return get(id);
        } catch (RuntimeException exception) {
            failPendingBatch(batch);
            throw exception;
        }
    }

    private BaseMetadata metadata(String appToken, String requestedTableId, String token) {
        JsonNode app = client.get("/open-apis/bitable/v1/apps/" + encode(appToken), token);
        String baseName = app.path("data").path("app").path("name").asText("未命名多维表格");
        JsonNode tables = client.get("/open-apis/bitable/v1/apps/" + encode(appToken) + "/tables?page_size=100", token);
        JsonNode selected = null;
        for (JsonNode table : tables.path("data").path("items")) {
            if (requestedTableId == null || requestedTableId.equals(table.path("table_id").asText())) {
                selected = table;
                break;
            }
        }
        if (selected == null) throw new IllegalArgumentException("链接中的数据表不存在，或多维表格没有数据表");
        return new BaseMetadata(baseName, selected.path("name").asText("未命名数据表"),
                selected.path("table_id").asText());
    }

    public DeleteResult delete(Long id) {
        SourceView source = get(id);
        return transactionTemplate.execute(status -> {
            int reportCount = jdbcTemplate.queryForObject(
                    "select count(*) from feishu_report where source_id=?", Integer.class, id);
            int sessionCount = jdbcTemplate.queryForObject("""
                    select count(distinct s.id)
                    from raw_session s join feishu_report f on f.session_id=s.session_id
                    where f.source_id=?
                    """, Integer.class, id);
            String targetSessions = """
                    select s.id from raw_session s join feishu_report f on f.session_id=s.session_id
                    where f.source_id=?
                    """;
            String targetSegments = "select id from question_segment where session_pk in (" + targetSessions + ")";
            String targetClusters = "select id from question_cluster where representative_session_pk in (" + targetSessions + ")";

            jdbcTemplate.update("delete from classification_evaluation where segment_id in (" + targetSegments
                    + ") or predicted_cluster_id in (" + targetClusters + ")", id, id);
            jdbcTemplate.update("delete from session_question where session_pk in (" + targetSessions
                    + ") or segment_id in (" + targetSegments + ") or cluster_id in (" + targetClusters + ")", id, id, id);
            jdbcTemplate.update("delete from question_cluster where representative_session_pk in (" + targetSessions + ")", id);
            jdbcTemplate.update("delete from question_segment where session_pk in (" + targetSessions + ")", id);
            jdbcTemplate.update("delete from raw_message where session_pk in (" + targetSessions + ")", id);
            jdbcTemplate.update("delete from session_ticket_link where session_pk in (" + targetSessions + ")", id);
            jdbcTemplate.update("delete from raw_session where id in (" + targetSessions + ")", id);
            jdbcTemplate.update("delete from feishu_report where source_id=?", id);
            jdbcTemplate.update("delete from feishu_base_source where id=?", id);
            return new DeleteResult(id, source.baseName(), source.tableName(), reportCount, sessionCount);
        });
    }

    private void sync(Long sourceId, String appToken, String tableId, String token, IngestBatch batch) {
        int count = 0;
        Long sourceTotal = null;
        int pageCount = 0;
        String pageToken = null;
        try {
            do {
                String path = "/open-apis/bitable/v1/apps/" + encode(appToken) + "/tables/" + encode(tableId)
                        + "/records?page_size=500" + (pageToken == null ? "" : "&page_token=" + encode(pageToken));
                JsonNode response = client.get(path, token);
                pageCount++;
                if (response.path("data").has("total")) {
                    sourceTotal = response.path("data").path("total").asLong();
                }
                for (JsonNode item : response.path("data").path("items")) {
                    upsertReport(sourceId, tableId, item);
                    count++;
                }
                pageToken = response.path("data").path("has_more").asBoolean(false)
                        ? response.path("data").path("page_token").asText(null) : null;
            } while (pageToken != null && !pageToken.isBlank());
            jdbcTemplate.update("update feishu_base_source set record_count=?, sync_status='SUCCESS', last_error=null, last_synced_at=?, updated_at=? where id=?",
                    count, now(), now(), sourceId);
            batch.recordSourcePage(500, sourceTotal == null ? (long) count : sourceTotal, pageCount);
            batch.complete(count, count, 0);
            batchRepository.save(batch);
        } catch (RuntimeException exception) {
            String error = exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage();
            jdbcTemplate.update("update feishu_base_source set sync_status='FAILED', last_error=?, updated_at=? where id=?",
                    error.substring(0, Math.min(1000, error.length())), now(), sourceId);
            batch.recordSourcePage(500, sourceTotal, pageCount == 0 ? null : pageCount);
            batch.complete(count + 1, count, 1);
            batchRepository.save(batch);
            throw exception;
        }
    }

    private IngestBatch newBatch(String operation) {
        return batchRepository.save(new IngestBatch(
                "FEISHU_BASE", "REPORT", operation + "-" + UUID.randomUUID()));
    }

    private void failPendingBatch(IngestBatch batch) {
        if (batch.getCompletedAt() != null) return;
        batch.complete(1, 0, 1);
        batchRepository.save(batch);
    }

    private void upsertReport(Long sourceId, String tableId, JsonNode item) {
        JsonNode fields = item.path("fields");
        String recordId = item.path("record_id").asText();
        String dialogueId = text(fields, "对话id", "对话ID", "会话id", "会话ID");
        LocalDateTime reportedAt = date(fields, "报备时间");
        String riskType = text(fields, "风险类型");
        String consultationPath = text(fields, "咨询路径");
        Long sessionId = "udesk".equalsIgnoreCase(consultationPath == null ? "" : consultationPath.trim())
                ? IngestionService.parseDialogueId(dialogueId) : null;
        String gameId = text(fields, "游戏ID", "游戏id");
        BigDecimal cumulativeRecharge = number(fields, "累充");
        String riskDescription = text(fields, "风险描述");
        String raw = json(fields);
        transactionTemplate.executeWithoutResult(status -> jdbcTemplate.update("""
                insert into feishu_report(record_token, reported_at, risk_type, consultation_path, dialogue_id,
                                          session_id, game_id, cumulative_recharge, risk_description, raw_payload,
                                          batch_id, source_id, table_id, source_record_id)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, cast(? as jsonb), null, ?, ?, ?)
                on conflict (record_token) do update set reported_at=excluded.reported_at, risk_type=excluded.risk_type,
                    consultation_path=excluded.consultation_path, dialogue_id=excluded.dialogue_id,
                    session_id=excluded.session_id, game_id=excluded.game_id,
                    cumulative_recharge=excluded.cumulative_recharge, risk_description=excluded.risk_description,
                    raw_payload=excluded.raw_payload, source_id=excluded.source_id, table_id=excluded.table_id,
                    source_record_id=excluded.source_record_id
                """, recordId, reportedAt == null ? null : Timestamp.valueOf(reportedAt), riskType, consultationPath,
                dialogueId, sessionId, gameId, cumulativeRecharge, riskDescription, raw, sourceId, tableId, recordId));
    }

    private Long upsertSource(String url, String appToken, String tableId, String baseName, String tableName) {
        return jdbcTemplate.queryForObject("""
                insert into feishu_base_source(source_url, app_token, table_id, base_name, table_name)
                values (?, ?, ?, ?, ?)
                on conflict (app_token, table_id) do update set source_url=excluded.source_url,
                    base_name=excluded.base_name, table_name=excluded.table_name, updated_at=current_timestamp
                returning id
                """, Long.class, url, appToken, tableId, baseName, tableName);
    }

    public List<SourceView> list() {
        return jdbcTemplate.query("select * from feishu_base_source order by updated_at desc", (rs, row) -> source(rs));
    }

    public SourceDetail detail(Long id) {
        SourceView source = get(id);
        List<ReportView> reports = jdbcTemplate.query("""
                select f.id, f.source_record_id, f.reported_at, f.risk_type, f.consultation_path, f.dialogue_id,
                       f.session_id, f.game_id, f.cumulative_recharge, f.risk_description, s.id as session_pk
                from feishu_report f left join raw_session s on s.session_id=f.session_id
                where f.source_id=?
                order by (s.id is not null) desc, f.reported_at desc nulls last, f.id desc
                """, (rs, row) -> new ReportView(rs.getLong("id"), rs.getString("source_record_id"),
                rs.getTimestamp("reported_at") == null ? null : rs.getTimestamp("reported_at").toLocalDateTime(),
                rs.getString("risk_type"), rs.getString("consultation_path"), rs.getString("dialogue_id"),
                (Long) rs.getObject("session_id"), rs.getString("game_id"), rs.getBigDecimal("cumulative_recharge"),
                rs.getString("risk_description"), (Long) rs.getObject("session_pk")), id);
        return new SourceDetail(source, reports);
    }

    private SourceView get(Long id) {
        return jdbcTemplate.query("select * from feishu_base_source where id=?", (rs, row) -> source(rs), id)
                .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("飞书多维表格不存在"));
    }

    private SourceView source(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new SourceView(rs.getLong("id"), rs.getString("source_url"), rs.getString("base_name"),
                rs.getString("table_name"), rs.getInt("record_count"), rs.getString("sync_status"),
                rs.getString("last_error"), rs.getTimestamp("last_synced_at") == null ? null : rs.getTimestamp("last_synced_at").toLocalDateTime());
    }

    private ResolvedBase resolve(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("飞书多维表格 URL 不能为空");
        URI uri = URI.create(value.trim());
        String host = uri.getHost();
        if (host == null || !(host.equals("feishu.cn") || host.endsWith(".feishu.cn") || host.equals("larksuite.com") || host.endsWith(".larksuite.com"))) {
            throw new IllegalArgumentException("只支持飞书或 Lark 多维表格链接");
        }
        String[] parts = uri.getPath().split("/");
        for (int i = 1; i < parts.length - 1; i++) {
            if ("base".equals(parts[i])) return new ResolvedBase(parts[i + 1], query(uri, "table"), null);
            if ("wiki".equals(parts[i])) return new ResolvedBase(null, query(uri, "table"), parts[i + 1]);
        }
        throw new IllegalArgumentException("无法从 URL 中识别多维表格 token");
    }

    private String query(URI uri, String key) {
        return UriComponentsBuilder.fromUri(uri).build().getQueryParams().getFirst(key);
    }
    private String encode(String value) { return java.net.URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8); }
    private String text(JsonNode fields, String... names) {
        for (String name : names) {
            JsonNode value = fields.get(name);
            if (value != null && !value.isNull()) {
                if (value.isTextual() || value.isNumber()) return value.asText().trim();
                if (value.isArray()) {
                    List<String> parts = new ArrayList<>(); value.forEach(v -> parts.add(v.path("text").asText(v.asText())));
                    return String.join("、", parts).trim();
                }
                return value.path("text").asText(value.toString()).trim();
            }
        }
        return null;
    }
    private LocalDateTime date(JsonNode fields, String name) {
        JsonNode value = fields.get(name);
        if (value == null || value.isNull()) return null;
        long epoch = value.isNumber() ? value.asLong() : 0;
        return epoch > 0 ? LocalDateTime.ofInstant(Instant.ofEpochMilli(epoch), ZoneId.of("Asia/Shanghai")) : null;
    }
    private BigDecimal number(JsonNode fields, String name) {
        JsonNode value = fields.get(name);
        if (value == null || value.isNull()) return null;
        try {
            return new BigDecimal(value.asText().trim().replace(",", ""));
        } catch (NumberFormatException exception) {
            return null;
        }
    }
    private String json(JsonNode value) { try { return objectMapper.writeValueAsString(value); } catch (Exception e) { throw new IllegalArgumentException("飞书记录无法序列化", e); } }
    private Timestamp now() { return Timestamp.valueOf(LocalDateTime.now()); }

    private record ResolvedBase(String appToken, String tableId, String wikiToken) {}
    private record SourceKey(String appToken, String tableId) {}
    private record BaseMetadata(String baseName, String tableName, String tableId) {}
    public record SourceView(Long id, String sourceUrl, String baseName, String tableName, int recordCount,
                             String syncStatus, String lastError, LocalDateTime lastSyncedAt) {}
    public record ReportView(Long id, String recordId, LocalDateTime reportedAt, String riskType,
                             String consultationPath, String dialogueId, Long sessionId,
                             String gameId, BigDecimal cumulativeRecharge, String riskDescription,
                             Long sessionPk) {}
    public record SourceDetail(SourceView source, List<ReportView> reports) {}
    public record DeleteResult(Long sourceId, String baseName, String tableName,
                               int deletedRecordCount, int deletedSessionCount) {}
}
