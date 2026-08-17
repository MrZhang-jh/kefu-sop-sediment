package com.boke.kefusopsediment.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.OffsetDateTime;

@Entity
@Table(name = "raw_ticket", uniqueConstraints = @UniqueConstraint(name = "uk_udesk_ticket_id", columnNames = "udesk_ticket_id"))
public class RawTicket {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "udesk_ticket_id", nullable = false)
    private Long udeskTicketId;
    private String subject;
    @Column(columnDefinition = "text") private String content;
    @Column(name = "content_type") private String contentType;
    private String platform;
    private String priority;
    @Column(name = "user_name") private String userName;
    @Column(name = "user_email") private String userEmail;
    @Column(name = "user_cellphone") private String userCellphone;
    private String assignee;
    @Column(name = "assignee_id") private Long assigneeId;
    @Column(name = "user_group_id") private Long userGroupId;
    @Column(name = "user_group_name") private String userGroupName;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "custom_fields", columnDefinition = "jsonb") private String customFields;
    @Column(name = "solving_at") private OffsetDateTime solvingAt;
    @Column(name = "replied_by") private String repliedBy;
    private String status;
    @Column(name = "source_created_at") private OffsetDateTime sourceCreatedAt;
    @Column(name = "source_updated_at") private OffsetDateTime sourceUpdatedAt;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "raw_payload", columnDefinition = "jsonb") private String rawPayload;
    @Column(name = "batch_id", nullable = false) private Long batchId;

    protected RawTicket() {}
    public RawTicket(Long udeskTicketId, String subject, String content, String contentType, String platform,
                     String priority, String status, String userName, String userEmail, String userCellphone,
                     String assignee, Long assigneeId, Long userGroupId, String userGroupName, String customFields,
                     OffsetDateTime solvingAt, String repliedBy, OffsetDateTime sourceCreatedAt,
                     OffsetDateTime sourceUpdatedAt, String rawPayload, Long batchId) {
        this.udeskTicketId = udeskTicketId;
        this.subject = subject;
        this.content = content;
        this.contentType = contentType;
        this.platform = platform;
        this.priority = priority;
        this.status = status;
        this.userName = userName;
        this.userEmail = userEmail;
        this.userCellphone = userCellphone;
        this.assignee = assignee;
        this.assigneeId = assigneeId;
        this.userGroupId = userGroupId;
        this.userGroupName = userGroupName;
        this.customFields = customFields;
        this.solvingAt = solvingAt;
        this.repliedBy = repliedBy;
        this.sourceCreatedAt = sourceCreatedAt;
        this.sourceUpdatedAt = sourceUpdatedAt;
        this.rawPayload = rawPayload;
        this.batchId = batchId;
    }

    public Long getId() { return id; }

    public void refreshFrom(RawTicket source) {
        this.subject = source.subject;
        this.content = source.content;
        this.contentType = source.contentType;
        this.platform = source.platform;
        this.priority = source.priority;
        this.status = source.status;
        this.userName = source.userName;
        this.userEmail = source.userEmail;
        this.userCellphone = source.userCellphone;
        this.assignee = source.assignee;
        this.assigneeId = source.assigneeId;
        this.userGroupId = source.userGroupId;
        this.userGroupName = source.userGroupName;
        this.customFields = source.customFields;
        this.solvingAt = source.solvingAt;
        this.repliedBy = source.repliedBy;
        this.sourceCreatedAt = source.sourceCreatedAt;
        this.sourceUpdatedAt = source.sourceUpdatedAt;
        this.rawPayload = source.rawPayload;
        this.batchId = source.batchId;
    }

    public Long getUdeskTicketId() { return udeskTicketId; }
    public String getSubject() { return subject; }
    public String getContent() { return content; }
    public String getContentType() { return contentType; }
    public String getPlatform() { return platform; }
    public String getPriority() { return priority; }
    public String getStatus() { return status; }
    public String getUserName() { return userName; }
    public String getUserEmail() { return userEmail; }
    public String getUserCellphone() { return userCellphone; }
    public String getAssignee() { return assignee; }
    public Long getAssigneeId() { return assigneeId; }
    public Long getUserGroupId() { return userGroupId; }
    public String getUserGroupName() { return userGroupName; }
    public String getCustomFields() { return customFields; }
    public OffsetDateTime getSolvingAt() { return solvingAt; }
    public String getRepliedBy() { return repliedBy; }
    public OffsetDateTime getSourceCreatedAt() { return sourceCreatedAt; }
    public OffsetDateTime getSourceUpdatedAt() { return sourceUpdatedAt; }
}
