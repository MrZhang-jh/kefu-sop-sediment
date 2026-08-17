package com.boke.kefusopsediment.repository;

import com.boke.kefusopsediment.domain.RawTicket;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import java.util.Optional;

public interface RawTicketRepository extends JpaRepository<RawTicket, Long> {
    Optional<RawTicket> findByUdeskTicketId(Long udeskTicketId);
    @Query(value = """
            select t.* from raw_ticket t
            order by exists (
                select 1 from session_ticket_link l
                where l.udesk_ticket_id = t.udesk_ticket_id
                  and l.association_status = 'STRONG' and l.confidence_score >= 90 and l.verified is not false
            ) desc, t.source_created_at desc nulls last, t.id desc
            """, countQuery = "select count(*) from raw_ticket", nativeQuery = true)
    Page<RawTicket> findAllLinkedFirst(Pageable pageable);
}
