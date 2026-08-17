package com.boke.kefusopsediment.repository;

import com.boke.kefusopsediment.domain.IngestBatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.Optional;

public interface IngestBatchRepository extends JpaRepository<IngestBatch, Long> {
    Optional<IngestBatch> findBySourceAndIdempotencyKey(String source, String idempotencyKey);
    Page<IngestBatch> findAllByOrderByCreatedAtDesc(Pageable pageable);
    Page<IngestBatch> findByDataTypeNotOrderByCreatedAtDesc(String dataType, Pageable pageable);
}
