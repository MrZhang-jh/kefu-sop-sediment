package com.boke.kefusopsediment.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "session_ticket_link", uniqueConstraints = @UniqueConstraint(
        name = "uk_session_ticket_link", columnNames = {"session_pk", "udesk_ticket_id"}), indexes = {
        @Index(name = "idx_link_udesk_ticket_id", columnList = "udesk_ticket_id")
})
public class SessionTicketLink {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "session_pk", nullable = false)
    private Long sessionPk;
    @Column(name = "udesk_ticket_id", nullable = false)
    private Long udeskTicketId;
    @Column(name = "batch_id", nullable = false)
    private Long batchId;
    @Column(name = "relation_type", nullable = false, length = 32)
    private String relationType;
    @Column(name = "confidence_score", nullable = false)
    private Integer confidenceScore;
    @Column(name = "association_status", nullable = false, length = 16)
    private String associationStatus;
    @Column(name = "verified")
    private Boolean verified;
    @Column(name = "evidence_fields", nullable = false, columnDefinition = "jsonb")
    private String evidenceFields;

    protected SessionTicketLink() {}

    public SessionTicketLink(Long sessionPk, Long udeskTicketId, Long batchId) {
        this.sessionPk = sessionPk;
        this.udeskTicketId = udeskTicketId;
        this.batchId = batchId;
        this.relationType = "TICKET_IDS_EXACT";
        this.confidenceScore = 100;
        this.associationStatus = "STRONG";
        this.verified = true;
        this.evidenceFields = "[\"ticket_ids\",\"udesk_ticket_id\"]";
    }
}
