package com.boke.kefusopsediment.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class GameProjectAliasService {
    private final JdbcTemplate jdbcTemplate;

    public GameProjectAliasService(JdbcTemplate jdbcTemplate) { this.jdbcTemplate = jdbcTemplate; }

    @Transactional(readOnly = true)
    public List<ProjectAlias> list() {
        return jdbcTemplate.query("""
                select id, alias_name, standard_name, enabled, created_at, updated_at
                from game_project_alias order by standard_name, alias_name
                """, (rs, row) -> new ProjectAlias(rs.getLong("id"), rs.getString("alias_name"),
                rs.getString("standard_name"), rs.getBoolean("enabled"),
                rs.getTimestamp("created_at").toLocalDateTime(), rs.getTimestamp("updated_at").toLocalDateTime()));
    }

    @Transactional(readOnly = true)
    public Map<String, String> activeMappings() {
        return jdbcTemplate.query("""
                select alias_name, standard_name from game_project_alias where enabled
                """, (rs, row) -> Map.entry(rs.getString("alias_name").trim().toLowerCase(Locale.ROOT),
                rs.getString("standard_name").trim())).stream().collect(Collectors.toMap(
                Map.Entry::getKey, Map.Entry::getValue, (first, ignored) -> first));
    }

    public String resolve(String robotName, Map<String, String> mappings) {
        if (robotName == null || robotName.isBlank()) return "未知项目";
        String normalized = robotName.trim();
        return mappings.getOrDefault(normalized.toLowerCase(Locale.ROOT), normalized);
    }

    @Transactional
    public ProjectAlias save(String aliasName, String standardName, boolean enabled) {
        String alias = required(aliasName, "aliasName");
        String standard = required(standardName, "standardName");
        jdbcTemplate.update("""
                insert into game_project_alias(alias_name, standard_name, enabled, created_at, updated_at)
                values (?, ?, ?, current_timestamp, current_timestamp)
                on conflict (alias_name) do update
                set standard_name = excluded.standard_name, enabled = excluded.enabled, updated_at = current_timestamp
                """, alias, standard, enabled);
        jdbcTemplate.update("update raw_session set project_classified_at = null where trim(robot_name) = ?", alias);
        jdbcTemplate.update("""
                update question_cluster
                set category_path = ? || substring(category_path from length(project_name) + 1),
                    project_name = ?, updated_at = current_timestamp
                where project_name = ?
                """, standard, standard, alias);
        return list().stream().filter(item -> item.aliasName().equals(alias)).findFirst().orElseThrow();
    }

    private String required(String value, String field) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(field + " must not be blank");
        return value.trim();
    }

    public record ProjectAlias(Long id, String aliasName, String standardName, boolean enabled,
                               LocalDateTime createdAt, LocalDateTime updatedAt) {}
}
