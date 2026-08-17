package com.boke.kefusopsediment.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class PromptSettingService {
    private final JdbcTemplate jdbcTemplate;
    public PromptSettingService(JdbcTemplate jdbcTemplate) { this.jdbcTemplate = jdbcTemplate; }

    @Transactional(readOnly = true)
    public PromptSettings get() {
        return jdbcTemplate.query("select * from prompt_template where active", (rs, row) -> map(rs)).stream()
                .findFirst().orElseThrow(() -> new IllegalStateException("未配置启用的 Prompt 模板"));
    }

    @Transactional(readOnly = true)
    public List<PromptSettings> list() {
        return jdbcTemplate.query("select * from prompt_template order by active desc, updated_at desc", (rs, row) -> map(rs));
    }

    @Transactional
    public PromptSettings create(PromptTemplateInput input) {
        Long id = jdbcTemplate.queryForObject("""
                insert into prompt_template(template_name, description, core_question_prompt, standard_qa_prompt,
                                            retry_prompt, version, active, system_default, created_at, updated_at)
                values (?, ?, ?, ?, ?, 1, false, false, current_timestamp, current_timestamp) returning id
                """, Long.class, required(input.templateName(), "templateName"), input.description(),
                required(input.coreQuestionPrompt(), "coreQuestionPrompt"),
                required(input.standardQaPrompt(), "standardQaPrompt"), required(input.retryPrompt(), "retryPrompt"));
        return get(id);
    }

    @Transactional
    public PromptSettings update(Long id, PromptTemplateInput input) {
        int updated = jdbcTemplate.update("""
                update prompt_template set template_name = ?, description = ?, core_question_prompt = ?,
                    standard_qa_prompt = ?, retry_prompt = ?, version = version + 1, updated_at = current_timestamp
                where id = ?
                """, required(input.templateName(), "templateName"), input.description(),
                required(input.coreQuestionPrompt(), "coreQuestionPrompt"),
                required(input.standardQaPrompt(), "standardQaPrompt"), required(input.retryPrompt(), "retryPrompt"), id);
        if (updated == 0) throw new IllegalArgumentException("Prompt 模板不存在：" + id);
        return get(id);
    }

    @Transactional
    public PromptSettings activate(Long id) {
        Integer count = jdbcTemplate.queryForObject("select count(*) from prompt_template where id = ?", Integer.class, id);
        if (count == null || count == 0) throw new IllegalArgumentException("Prompt 模板不存在：" + id);
        jdbcTemplate.update("update prompt_template set active = false where active");
        jdbcTemplate.update("update prompt_template set active = true, updated_at = current_timestamp where id = ?", id);
        return get(id);
    }

    private PromptSettings get(Long id) {
        return jdbcTemplate.query("select * from prompt_template where id = ?", (rs, row) -> map(rs), id).stream()
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Prompt 模板不存在：" + id));
    }

    private PromptSettings map(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new PromptSettings(rs.getLong("id"), rs.getString("template_name"), rs.getString("description"),
                rs.getString("core_question_prompt"), rs.getString("standard_qa_prompt"), rs.getString("retry_prompt"),
                "prompt-" + rs.getLong("id") + "-v" + rs.getInt("version"), rs.getBoolean("active"),
                rs.getBoolean("system_default"), rs.getTimestamp("updated_at").toLocalDateTime());
    }

    private String required(String value, String field) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(field + " must not be blank");
        return value.trim();
    }

    public record PromptSettings(Long id, String templateName, String description, String coreQuestionPrompt,
                                 String standardQaPrompt, String retryPrompt, String version, boolean active,
                                 boolean systemDefault, LocalDateTime updatedAt) {}
    public record PromptTemplateInput(String templateName, String description, String coreQuestionPrompt,
                                      String standardQaPrompt, String retryPrompt) {}
}
