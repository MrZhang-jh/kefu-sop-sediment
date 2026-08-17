package com.boke.kefusopsediment.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "data_quality_record", indexes = {
        @Index(name = "idx_quality_status_reason", columnList = "validity_status,reason"),
        @Index(name = "idx_quality_created_at", columnList = "created_at")
})
public class DataQualityRecord {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "batch_id", nullable = false) private Long batchId;
    @Column(nullable = false, length = 32) private String source;
    @Column(name = "object_type", nullable = false, length = 32) private String objectType;
    @Column(name = "object_key", length = 128) private String objectKey;
    @Column(nullable = false, length = 32) private String stage;
    @Enumerated(EnumType.STRING) @Column(name = "validity_status", nullable = false, length = 16) private ValidityStatus validityStatus;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private InvalidReason reason;
    @Column(name = "rule_version", nullable = false, length = 16) private String ruleVersion;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt;

    protected DataQualityRecord() {}
    public DataQualityRecord(Long batchId, String source, String objectType, String objectKey, String stage,
                             ValidityStatus validityStatus, InvalidReason reason) {
        this.batchId = batchId;
        this.source = source;
        this.objectType = objectType;
        this.objectKey = objectKey;
        this.stage = stage;
        this.validityStatus = validityStatus;
        this.reason = reason;
        this.ruleVersion = "v1";
        this.createdAt = LocalDateTime.now();
    }
    public Long getId() { return id; }
    public Long getBatchId() { return batchId; }
    public String getSource() { return source; }
    public String getObjectType() { return objectType; }
    public String getObjectKey() { return objectKey; }
    public String getStage() { return stage; }
    public ValidityStatus getValidityStatus() { return validityStatus; }
    public InvalidReason getReason() { return reason; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
