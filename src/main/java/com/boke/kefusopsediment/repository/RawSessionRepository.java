package com.boke.kefusopsediment.repository;

import com.boke.kefusopsediment.domain.RawSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import java.util.Optional;
import java.util.List;
import org.springframework.data.domain.Pageable;

public interface RawSessionRepository extends JpaRepository<RawSession, Long>, JpaSpecificationExecutor<RawSession> {
    Optional<RawSession> findBySessionIdAndSubSessionId(Long sessionId, Long subSessionId);
    @Query("select distinct s.gameProject from RawSession s where s.gameProject is not null order by s.gameProject")
    java.util.List<String> findDistinctGameProjects();
    List<RawSession> findByValidConversationIsNullOrderByCreatedAtAsc(Pageable pageable);
}
