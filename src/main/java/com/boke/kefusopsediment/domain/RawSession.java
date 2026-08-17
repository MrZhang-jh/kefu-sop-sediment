package com.boke.kefusopsediment.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.LocalDateTime;

@Entity
@Table(name = "raw_session", uniqueConstraints = @UniqueConstraint(name = "uk_session_sub_session", columnNames = {"session_id", "sub_session_id"}), indexes = @Index(name = "idx_session_created_at", columnList = "created_at"))
public class RawSession {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "session_id", nullable = false)
    private Long sessionId;
    @Column(name = "sub_session_id", nullable = false)
    private Long subSessionId;
    @Column(name = "note_id") private Long noteId;
    @Column(name = "customer_id")
    private Long customerId;
    @Column(name = "customer_name") private String customerName;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "customer_custom_fields", columnDefinition = "jsonb") private String customerCustomFields;
    @Column(name = "agent_id")
    private Long agentId;
    @Column(name = "agent_nick_name") private String agentNickName;
    @Column(name = "created_at")
    private LocalDateTime createdAt;
    @Column(name = "closed_at")
    private LocalDateTime closedAt;
    @Column(name = "ticket_num")
    private Integer ticketNum;
    @Column(name = "resp_seconds") private Integer respSeconds;
    @Column(name = "avg_resp_seconds") private Integer avgRespSeconds;
    @Column(name = "queue_seconds") private String queueSeconds;
    @Column(name = "sustain_seconds") private Integer sustainSeconds;
    @Column(name = "survey_vote_id") private Long surveyVoteId;
    @Column(name = "survey_option_id") private Long surveyOptionId;
    @Column(name = "resolved_state_title") private String resolvedStateTitle;
    @Column(name = "resolved_state_name") private String resolvedStateName;
    @Column(name = "resolved_state_value") private String resolvedStateValue;
    private String platform;
    @Column(name = "belong_queue") private String belongQueue;
    @Column(name = "agent_msg_num") private Integer agentMsgNum;
    @Column(name = "customer_msg_num") private Integer customerMsgNum;
    private String source;
    @Column(name = "source_url", length = 1024) private String sourceUrl;
    @Column(name = "queue_start_time") private LocalDateTime queueStartTime;
    @Column(name = "conversations_num_today") private Integer conversationsNumToday;
    @Column(name = "agent_invite_vote_count") private Integer agentInviteVoteCount;
    @Column(name = "search_keyword") private String searchKeyword;
    @Column(name = "custom_channel") private String customChannel;
    @Column(name = "organization_id") private Long organizationId;
    @Column(name = "last_response") private String lastResponse;
    @Column(name = "alert_num") private Integer alertNum;
    @Column(name = "alert_desc") private String alertDesc;
    @Column(name = "ticket_nos") private String ticketNos;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "ticket_ids", columnDefinition = "jsonb") private String ticketIds;
    @Column(name = "im_web_plugin_id") private Long imWebPluginId;
    private String sender;
    @Column(name = "active_guest") private String activeGuest;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "menu_names", columnDefinition = "jsonb") private String menuNames;
    @Column(name = "transfer_to_agent") private Boolean transferToAgent;
    @Column(name = "robot_id") private Long robotId;
    @Column(name = "robot_name") private String robotName;
    @Column(name = "game_project") private String gameProject;
    @Column(name = "project_classified_at") private LocalDateTime projectClassifiedAt;
    @Column(name = "valid_conversation") private Boolean validConversation;
    @Column(name = "close_method") private String closeMethod;
    @Column(name = "robot_session_id") private Long robotSessionId;
    @Column(name = "robot_side_session_id") private String robotSideSessionId;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "resolved_state", columnDefinition = "jsonb") private String resolvedState;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "session_suspend_record", columnDefinition = "jsonb") private String sessionSuspendRecord;
    @Column(name = "way_of_open_session") private String wayOfOpenSession;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "web_info", columnDefinition = "jsonb") private String webInfo;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "raw_payload", columnDefinition = "jsonb")
    private String rawPayload;
    @Column(name = "batch_id", nullable = false)
    private Long batchId;

    protected RawSession() {}

    public RawSession(Long sessionId, Long subSessionId, Long noteId, Long customerId, String customerName,
                      String customerCustomFields, Long agentId, String agentNickName, LocalDateTime createdAt,
                      LocalDateTime closedAt, Integer respSeconds, Integer avgRespSeconds, String queueSeconds,
                      Integer sustainSeconds, Long surveyVoteId, Long surveyOptionId, String resolvedStateTitle, String resolvedStateName,
                      String resolvedStateValue, String platform, String belongQueue, Integer agentMsgNum,
                      Integer customerMsgNum, String source, String sourceUrl, LocalDateTime queueStartTime,
                      Integer conversationsNumToday, Integer agentInviteVoteCount, String searchKeyword,
                      String customChannel, Long organizationId, String lastResponse, Integer alertNum, String alertDesc,
                      Integer ticketNum, String ticketNos, String ticketIds, Long imWebPluginId, String sender,
                      String activeGuest, String menuNames,
                      Boolean transferToAgent, Long robotId, String robotName, String closeMethod,
                      Long robotSessionId, String robotSideSessionId, String resolvedState, String sessionSuspendRecord,
                      String wayOfOpenSession, String webInfo,
                      String rawPayload, Long batchId) {
        this.sessionId = sessionId;
        this.subSessionId = subSessionId;
        this.noteId = noteId;
        this.customerId = customerId;
        this.customerName = customerName;
        this.customerCustomFields = customerCustomFields;
        this.agentId = agentId;
        this.agentNickName = agentNickName;
        this.createdAt = createdAt;
        this.closedAt = closedAt;
        this.respSeconds = respSeconds;
        this.avgRespSeconds = avgRespSeconds;
        this.queueSeconds = queueSeconds;
        this.sustainSeconds = sustainSeconds;
        this.surveyVoteId = surveyVoteId;
        this.surveyOptionId = surveyOptionId;
        this.resolvedStateTitle = resolvedStateTitle;
        this.resolvedStateName = resolvedStateName;
        this.resolvedStateValue = resolvedStateValue;
        this.platform = platform;
        this.belongQueue = belongQueue;
        this.agentMsgNum = agentMsgNum;
        this.customerMsgNum = customerMsgNum;
        this.source = source;
        this.sourceUrl = sourceUrl;
        this.queueStartTime = queueStartTime;
        this.conversationsNumToday = conversationsNumToday;
        this.agentInviteVoteCount = agentInviteVoteCount;
        this.searchKeyword = searchKeyword;
        this.customChannel = customChannel;
        this.organizationId = organizationId;
        this.lastResponse = lastResponse;
        this.alertNum = alertNum;
        this.alertDesc = alertDesc;
        this.ticketNum = ticketNum;
        this.ticketNos = ticketNos;
        this.ticketIds = ticketIds;
        this.imWebPluginId = imWebPluginId;
        this.sender = sender;
        this.activeGuest = activeGuest;
        this.menuNames = menuNames;
        this.transferToAgent = transferToAgent;
        this.robotId = robotId;
        this.robotName = robotName;
        this.closeMethod = closeMethod;
        this.robotSessionId = robotSessionId;
        this.robotSideSessionId = robotSideSessionId;
        this.resolvedState = resolvedState;
        this.sessionSuspendRecord = sessionSuspendRecord;
        this.wayOfOpenSession = wayOfOpenSession;
        this.webInfo = webInfo;
        this.rawPayload = rawPayload;
        this.batchId = batchId;
    }

    public Long getId() { return id; }
    public Long getSessionId() { return sessionId; }
    public Long getSubSessionId() { return subSessionId; }
    public String getCustomerName() { return customerName; }
    public String getAgentNickName() { return agentNickName; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getClosedAt() { return closedAt; }
    public Integer getTicketNum() { return ticketNum; }
    public Boolean getTransferToAgent() { return transferToAgent; }
    public String getCloseMethod() { return closeMethod; }
    public String getResolvedStateTitle() { return resolvedStateTitle; }
    public String getResolvedStateName() { return resolvedStateName; }
    public String getResolvedStateValue() { return resolvedStateValue; }
    public String getPlatform() { return platform; }
    public String getGameProject() { return gameProject; }
    public LocalDateTime getProjectClassifiedAt() { return projectClassifiedAt; }
    public Boolean getValidConversation() { return validConversation; }

    public void updateConversationValidity(Boolean validConversation) {
        this.validConversation = validConversation;
    }

    public void classifyProject(String gameProject, LocalDateTime classifiedAt) {
        this.gameProject = gameProject;
        this.projectClassifiedAt = classifiedAt;
    }

    public void updateReview(String resolvedStateTitle, String resolvedStateName, String resolvedStateValue) {
        this.resolvedStateTitle = resolvedStateTitle;
        this.resolvedStateName = resolvedStateName;
        this.resolvedStateValue = resolvedStateValue;
    }
}
