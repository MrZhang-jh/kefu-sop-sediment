package com.boke.kefusopsediment.service;

import com.boke.kefusopsediment.domain.RawTicket;
import com.boke.kefusopsediment.repository.RawTicketRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class TicketService {
    private final RawTicketRepository ticketRepository;
    private final JdbcTemplate jdbcTemplate;

    public TicketService(RawTicketRepository ticketRepository, JdbcTemplate jdbcTemplate) {
        this.ticketRepository = ticketRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public Page<TicketView> list(int page, int size) {
        Page<RawTicket> tickets = ticketRepository.findAllLinkedFirst(
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
        Map<Long, List<Long>> sessionIds = linkedSessionIds(tickets.getContent());
        return tickets.map(ticket -> view(ticket,
                sessionIds.getOrDefault(ticket.getUdeskTicketId(), List.of())));
    }

    private Map<Long, List<Long>> linkedSessionIds(List<RawTicket> tickets) {
        if (tickets.isEmpty()) return Map.of();
        List<Long> ticketIds = tickets.stream().map(RawTicket::getUdeskTicketId).toList();
        String placeholders = ticketIds.stream().map(ignored -> "?").collect(Collectors.joining(","));
        Map<Long, List<Long>> result = new HashMap<>();
        List<Object> parameters = new ArrayList<>(ticketIds);
        parameters.addAll(ticketIds);
        List<SessionBinding> bindings = jdbcTemplate.query("""
                select l.udesk_ticket_id, s.session_id
                from session_ticket_link l
                join raw_session s on s.id = l.session_pk
                where l.udesk_ticket_id in (%s)
                  and l.association_status = 'STRONG'
                  and l.confidence_score >= 90
                  and l.verified is not false
                union
                select t.udesk_ticket_id, s.session_id
                from raw_ticket t
                join raw_session s on s.ticket_ids @> jsonb_build_array(t.udesk_ticket_id)
                where t.udesk_ticket_id in (%s)
                  and not exists (
                    select 1 from session_ticket_link existing
                    where existing.session_pk = s.id
                      and existing.udesk_ticket_id = t.udesk_ticket_id
                  )
                order by udesk_ticket_id, session_id
                """.formatted(placeholders, placeholders), (rs, row) -> new SessionBinding(
                rs.getLong("udesk_ticket_id"), rs.getLong("session_id")), parameters.toArray());
        bindings.forEach(binding -> {
            List<Long> ids = result.computeIfAbsent(binding.ticketId(), ignored -> new ArrayList<>());
            if (!ids.contains(binding.sessionId())) ids.add(binding.sessionId());
        });
        return result;
    }

    @Transactional(readOnly = true)
    public TicketDetail detail(Long id, int page, int size) {
        RawTicket ticket = ticketRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("ticket not found: " + id));
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Long total = jdbcTemplate.queryForObject(
                "select count(*) from session_ticket_link where udesk_ticket_id = ?",
                Long.class, ticket.getUdeskTicketId());
        List<LinkedSessionView> sessions = jdbcTemplate.query("""
                select l.id as link_id, l.relation_type, l.confidence_score, l.association_status, l.verified,
                       s.id, s.session_id, s.sub_session_id, s.customer_name, s.agent_nick_name,
                       s.created_at, s.closed_at, count(m.id) as message_count
                from session_ticket_link l
                join raw_session s on s.id = l.session_pk
                left join raw_message m on m.session_pk = s.id
                where l.udesk_ticket_id = ?
                group by l.id, s.id
                order by s.created_at desc nulls last
                limit ? offset ?
                """, (rs, row) -> new LinkedSessionView(rs.getLong("id"), rs.getLong("session_id"),
                rs.getLong("sub_session_id"), rs.getString("customer_name"), rs.getString("agent_nick_name"),
                rs.getTimestamp("created_at") == null ? null : rs.getTimestamp("created_at").toLocalDateTime(),
                rs.getTimestamp("closed_at") == null ? null : rs.getTimestamp("closed_at").toLocalDateTime(),
                rs.getLong("message_count"), rs.getLong("link_id"), rs.getString("relation_type"),
                rs.getInt("confidence_score"), rs.getString("association_status"),
                rs.getObject("verified", Boolean.class)), ticket.getUdeskTicketId(), safeSize, safePage * safeSize);
        long count = total == null ? 0 : total;
        return new TicketDetail(fullView(ticket), sessions, safePage, safeSize, count,
                (count + safeSize - 1) / safeSize);
    }

    @Transactional
    public LinkReviewResult reviewLink(Long linkId, boolean accepted) {
        int updated = jdbcTemplate.update("""
                update session_ticket_link
                set verified = ?, association_status = ?, confidence_score = ?
                where id = ?
                """, accepted, accepted ? "STRONG" : "REJECTED", accepted ? 100 : 0, linkId);
        if (updated == 0) throw new IllegalArgumentException("工单关联不存在：" + linkId);
        return new LinkReviewResult(linkId, accepted, accepted ? "STRONG" : "REJECTED", accepted ? 100 : 0);
    }

    private TicketView view(RawTicket ticket, List<Long> sessionIds) {
        return new TicketView(ticket.getId(), ticket.getUdeskTicketId(), ticket.getSubject(), ticket.getContent(),
                ticket.getPlatform(), ticket.getPriority(), ticket.getStatus(), ticket.getUserName(),
                ticket.getAssignee(), ticket.getUserGroupName(), ticket.getRepliedBy(),
                ticket.getSourceCreatedAt(), ticket.getSourceUpdatedAt(), sessionIds);
    }

    private TicketFullView fullView(RawTicket ticket) {
        return new TicketFullView(ticket.getId(), ticket.getUdeskTicketId(), ticket.getSubject(), ticket.getContent(),
                ticket.getContentType(), ticket.getPlatform(), ticket.getPriority(), ticket.getStatus(),
                ticket.getUserName(), ticket.getUserEmail(), ticket.getUserCellphone(), ticket.getAssignee(),
                ticket.getAssigneeId(), ticket.getUserGroupId(), ticket.getUserGroupName(), ticket.getCustomFields(),
                ticket.getSolvingAt(), ticket.getRepliedBy(), ticket.getSourceCreatedAt(), ticket.getSourceUpdatedAt());
    }

    public record TicketView(Long id, Long ticketId, String subject, String content, String platform,
                             String priority, String status, String userName, String assignee,
                             String userGroupName, String repliedBy, OffsetDateTime createdAt,
                             OffsetDateTime updatedAt, List<Long> sessionIds) {}
    public record TicketFullView(Long id, Long ticketId, String subject, String content, String contentType,
                                 String platform, String priority, String status, String userName, String userEmail,
                                 String userCellphone, String assignee, Long assigneeId, Long userGroupId,
                                 String userGroupName, String customFields, OffsetDateTime solvingAt, String repliedBy,
                                 OffsetDateTime createdAt, OffsetDateTime updatedAt) {}
    public record LinkedSessionView(Long id, Long sessionId, Long subSessionId, String customerName,
                                    String agentNickName, LocalDateTime createdAt, LocalDateTime closedAt,
                                    long messageCount, Long linkId, String relationType, int confidenceScore,
                                    String associationStatus, Boolean verified) {}
    public record TicketDetail(TicketFullView ticket, List<LinkedSessionView> sessions, int page, int size,
                               long totalElements, long totalPages) {}
    public record LinkReviewResult(Long linkId, boolean accepted, String associationStatus, int confidenceScore) {}
    private record SessionBinding(Long ticketId, Long sessionId) {}
}
