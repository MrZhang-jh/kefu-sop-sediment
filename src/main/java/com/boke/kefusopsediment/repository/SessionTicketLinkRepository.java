package com.boke.kefusopsediment.repository;

import com.boke.kefusopsediment.domain.SessionTicketLink;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SessionTicketLinkRepository extends JpaRepository<SessionTicketLink, Long> {
    boolean existsBySessionPkAndUdeskTicketId(Long sessionPk, Long udeskTicketId);
}

