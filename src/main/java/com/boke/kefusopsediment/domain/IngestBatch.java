package com.boke.kefusopsediment.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.LocalDateTime;

@Entity
@Table(name = "ingest_batch", uniqueConstraints = @UniqueConstraint(name = "uk_batch_source_key", columnNames = {"source", "idempotency_key"}))
public class IngestBatch {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 32)
    private String source;
    @Column(name = "data_type", nullable = false, length = 32)
    private String dataType;
    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32)
    private BatchStatus status;
    @Column(name = "total_count", nullable = false)
    private int totalCount;
    @Column(name = "success_count", nullable = false)
    private int successCount;
    @Column(name = "invalid_count", nullable = false)
    private int invalidCount;
    @Column(name = "source_page_size")
    private Integer sourcePageSize;
    @Column(name = "source_total")
    private Long sourceTotal;
    @Column(name = "source_total_pages")
    private Integer sourceTotalPages;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "execution_parameters", columnDefinition = "jsonb", nullable = false)
    private String executionParameters = "{}";
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    protected IngestBatch() {}

    public IngestBatch(String source, String dataType, String idempotencyKey) {
        this.source = source;
        this.dataType = dataType;
        this.idempotencyKey = idempotencyKey;
        this.status = BatchStatus.RECEIVED;
        this.createdAt = LocalDateTime.now();
    }

    public void complete(int total, int success, int invalid) {
        this.totalCount = total;
        this.successCount = success;
        this.invalidCount = invalid;
        this.status = invalid == 0 ? BatchStatus.SUCCESS : success == 0 ? BatchStatus.FAILED : BatchStatus.PARTIAL_SUCCESS;
        this.completedAt = LocalDateTime.now();
    }

    public void recordSourcePage(Integer pageSize, Long total, Integer totalPages) {
        this.sourcePageSize = pageSize;
        this.sourceTotal = total;
        this.sourceTotalPages = totalPages;
    }

    public void recordExecutionParameters(String executionParameters) {
        this.executionParameters = executionParameters == null || executionParameters.isBlank() ? "{}" : executionParameters;
    }

    public Long getId() { return id; }
    public String getSource() { return source; }
    public String getDataType() { return dataType; }
    public BatchStatus getStatus() { return status; }
    public int getTotalCount() { return totalCount; }
    public int getSuccessCount() { return successCount; }
    public int getInvalidCount() { return invalidCount; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public Integer getSourcePageSize() { return sourcePageSize; }
    public Long getSourceTotal() { return sourceTotal; }
    public Integer getSourceTotalPages() { return sourceTotalPages; }
    public String getExecutionParameters() { return executionParameters; }
}
