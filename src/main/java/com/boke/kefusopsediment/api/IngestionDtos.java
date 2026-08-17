package com.boke.kefusopsediment.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public final class IngestionDtos {
    private IngestionDtos() {}

    public record SessionBatchRequest(Integer status, String message, Integer size, Long total,
                                      @JsonProperty("total_pages") Integer totalPages,
                                      @JsonProperty("item") @NotEmpty List<@Valid SessionInput> sessions) {}

    public record SessionInput(
            @JsonProperty("session_id") Long sessionId, @JsonProperty("sub_session_id") Long subSessionId,
            @JsonProperty("note_id") Long noteId, @JsonProperty("customer_id") Long customerId,
            @JsonProperty("customer_name") String customerName,
            @JsonProperty("customer_custom_fields") Map<String, Object> customerCustomFields,
            @JsonProperty("agent_id") Long agentId, @JsonProperty("agent_nick_name") String agentNickName,
            @JsonProperty("created_at") String createdAt, @JsonProperty("closed_at") String closedAt,
            @JsonProperty("resp_seconds") Integer respSeconds,
            @JsonProperty("avg_resp_seconds") Integer avgRespSeconds,
            @JsonProperty("queue_seconds") String queueSeconds,
            @JsonProperty("sustain_seconds") Integer sustainSeconds,
            @JsonProperty("survey_vote_id") Long surveyVoteId,
            @JsonProperty("survey_option_id") Long surveyOptionId,
            @JsonProperty("resolved_state_title") String resolvedStateTitle,
            @JsonProperty("resolved_state_name") String resolvedStateName,
            @JsonProperty("resolved_state_value") String resolvedStateValue,
            String platform, @JsonProperty("belong_queue") String belongQueue,
            @JsonProperty("agent_msg_num") Integer agentMsgNum,
            @JsonProperty("customer_msg_num") Integer customerMsgNum,
            String source, @JsonProperty("source_url") String sourceUrl,
            @JsonProperty("queue_start_time") String queueStartTime,
            @JsonProperty("conversations_num_today") Integer conversationsNumToday,
            @JsonProperty("agent_invite_vote_count") Integer agentInviteVoteCount,
            @JsonProperty("search_keyword") String searchKeyword,
            @JsonProperty("custom_channel") String customChannel,
            @JsonProperty("organization_id") Long organizationId,
            @JsonProperty("last_response") String lastResponse,
            @JsonProperty("alert_num") Integer alertNum, @JsonProperty("alert_desc") String alertDesc,
            @JsonProperty("ticket_num") Integer ticketNum, @JsonProperty("ticket_nos") String ticketNos,
            @JsonProperty("im_web_plugin_id") Long imWebPluginId, String sender,
            @JsonProperty("active_guest") String activeGuest, @JsonProperty("menu_names") Object menuNames,
            @JsonProperty("transfer_to_agent") Boolean transferToAgent,
            @JsonProperty("robot_id") Long robotId, @JsonProperty("robot_name") String robotName,
            @JsonProperty("close_method") String closeMethod,
            @JsonProperty("robot_session_id") Long robotSessionId,
            @JsonProperty("robot_side_session_id") String robotSideSessionId,
            @JsonProperty("resolved_state") Object resolvedState,
            @JsonProperty("session_suspend_record") Object sessionSuspendRecord,
            @JsonProperty("way_of_open_session") String wayOfOpenSession,
            @JsonProperty("web_info") Map<String, Object> webInfo,
            @JsonProperty("ticket_ids") List<Long> ticketIds) {}

    public record SubSessionDetailRequest(Integer status, String message,
            @JsonProperty("im_sub_session_log") @NotEmpty List<@Valid SessionInput> sessions,
            @JsonProperty("im_log_infos") @NotEmpty List<@Valid ImLogInput> logs) {}

    public record ImLogInput(@NotNull Long id, @JsonProperty("created_at") String createdAt,
            @NotBlank String sender, @JsonProperty("user_id") Long userId, @NotBlank String content,
            @JsonProperty("session_id") @NotNull Long sessionId,
            @JsonProperty("sub_session_id") @NotNull Long subSessionId,
            @JsonProperty("survey_option_id") Long surveyOptionId) {}

    public record TicketBatchRequest(Integer status, String message, Integer size, Long total,
            @JsonProperty("total_pages") Integer totalPages,
            @JsonProperty("contents") @NotEmpty List<@Valid TicketInput> tickets) {}

    public record TicketInput(Long id, String subject, String content,
            @JsonProperty("content_type") String contentType, String platform, String priority, String status,
            String user, @JsonProperty("user_email") String userEmail,
            @JsonProperty("user_cellphone") String userCellphone, String assignee,
            @JsonProperty("assignee_id") Long assigneeId, @JsonProperty("user_group_id") Long userGroupId,
            @JsonProperty("user_group_name") String userGroupName,
            @JsonProperty("custom_fields") Map<String, Object> customFields,
            @JsonProperty("solving_at") String solvingAt, @JsonProperty("replied_by") String repliedBy,
            @JsonProperty("created_at") String createdAt, @JsonProperty("updated_at") String updatedAt) {}

    public record BatchResponse(Long batchId, String status, int totalCount, int successCount,
                                int invalidCount, boolean duplicateRequest) {}
}
