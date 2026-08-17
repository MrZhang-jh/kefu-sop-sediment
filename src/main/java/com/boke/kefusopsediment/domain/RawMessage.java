package com.boke.kefusopsediment.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.LocalDateTime;

@Entity
@Table(name = "raw_message", uniqueConstraints = @UniqueConstraint(name = "uk_message_source_id", columnNames = "source_message_id"), indexes = @Index(name = "idx_message_session_time", columnList = "session_pk,created_at"))
public class RawMessage {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "session_pk", nullable = false)
    private Long sessionPk;
    @Column(name = "source_message_id", nullable = false, length = 128)
    private String sourceMessageId;
    @Column(nullable = false, length = 16)
    private String sender;
    @Column(name = "user_id")
    private Long userId;
    @Column(name = "message_type", length = 32)
    private String messageType;
    @Column(name = "survey_option_id")
    private Long surveyOptionId;
    @Column(nullable = false, columnDefinition = "text")
    private String content;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "content_payload", columnDefinition = "jsonb")
    private String contentPayload;
    @Column(name = "created_at")
    private LocalDateTime createdAt;
    @Column(name = "sequence_no", nullable = false)
    private int sequenceNo;
    @Column(name = "content_hash", nullable = false, length = 64)
    private String contentHash;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "raw_payload", columnDefinition = "jsonb")
    private String rawPayload;

    protected RawMessage() {}

    public RawMessage(Long sessionPk, String sourceMessageId, String sender, String content, LocalDateTime createdAt,
                      int sequenceNo, String contentHash, String rawPayload) {
        this(sessionPk, sourceMessageId, sender, null, null, null, content, null, createdAt, sequenceNo,
                contentHash, rawPayload);
    }

    public RawMessage(Long sessionPk, String sourceMessageId, String sender, Long userId, String messageType,
                      Long surveyOptionId, String content, String contentPayload, LocalDateTime createdAt,
                      int sequenceNo, String contentHash, String rawPayload) {
        this.sessionPk = sessionPk;
        this.sourceMessageId = sourceMessageId;
        this.sender = sender;
        this.userId = userId;
        this.messageType = messageType;
        this.surveyOptionId = surveyOptionId;
        this.content = content;
        this.contentPayload = contentPayload;
        this.createdAt = createdAt;
        this.sequenceNo = sequenceNo;
        this.contentHash = contentHash;
        this.rawPayload = rawPayload;
    }

    public Long getId() { return id; }
    public String getSourceMessageId() { return sourceMessageId; }
    public String getSender() { return sender; }
    public String getMessageType() { return messageType; }
    public String getContent() { return content; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public int getSequenceNo() { return sequenceNo; }
}
