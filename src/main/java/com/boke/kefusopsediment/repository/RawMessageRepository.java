package com.boke.kefusopsediment.repository;

import com.boke.kefusopsediment.domain.RawMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface RawMessageRepository extends JpaRepository<RawMessage, Long> {
    boolean existsBySourceMessageId(String sourceMessageId);
    boolean existsByContentHashAndSessionPk(String contentHash, Long sessionPk);
    List<RawMessage> findAllBySessionPkOrderBySequenceNoAscCreatedAtAsc(Long sessionPk);
}
