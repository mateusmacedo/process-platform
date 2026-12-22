package dev.processplatform.board.persistence;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.board.core.domain.model.AutomationExecution;
import dev.processplatform.board.core.domain.model.AutomationExecution.ActionOutcome;
import dev.processplatform.board.core.domain.model.AutomationExecution.ActionResult;
import dev.processplatform.board.core.domain.model.AutomationExecution.Status;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/**
 * O registro de uma execução de automação, na partição do quadro. As ações
 * vão como texto JSON, na ordem em que rodaram, e {@code expiresAt} é o TTL do
 * item.
 */
@DynamoDbBean
public class AutomationRunItem {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String REASON_KEY = "reason";

  private String pk;
  private String sk;
  private String automationId;
  private String eventId;
  private String eventType;
  private Integer depth;
  private String at;
  private String status;
  private String reason;
  private String detail;
  private String actions;
  private Long expiresAt;

  static AutomationRunItem of(WorkspaceId workspace, BoardId board,
      AutomationExecution execution, Instant expiresAt) {
    AutomationRunItem item = new AutomationRunItem();
    item.pk = BoardTable.board(workspace, board);
    item.sk = BoardTable.execution(execution.automation(), execution.eventId());
    item.automationId = execution.automation().value();
    item.eventId = execution.eventId();
    item.eventType = execution.eventType();
    item.depth = execution.depth();
    item.at = execution.at().toString();
    item.status = execution.status().name();
    item.reason = execution.reason().orElse(null);
    item.detail = execution.detail().orElse(null);
    item.actions = actionsJson(execution.actions());
    item.expiresAt = expiresAt.getEpochSecond();
    return item;
  }

  AutomationExecution toExecution() {
    return new AutomationExecution(new AutomationId(automationId), eventId,
        eventType, depth, Instant.parse(at), Status.valueOf(status),
        Optional.ofNullable(reason), Optional.ofNullable(detail),
        actionsOf(actions));
  }

  private static String actionsJson(List<ActionResult> results) {
    ArrayNode array = JSON.createArrayNode();
    for (ActionResult result : results) {
      ObjectNode node = array.addObject();
      node.put("position", result.position());
      node.put("kind", result.kind());
      node.put("outcome", result.outcome().name());
      result.reason().ifPresent(text -> node.put(REASON_KEY, text));
    }
    return array.toString();
  }

  private static List<ActionResult> actionsOf(String json) {
    List<ActionResult> results = new ArrayList<>();
    try {
      for (JsonNode node : JSON.readTree(json)) {
        results.add(new ActionResult(node.get("position").asInt(),
            node.get("kind").asText(),
            ActionOutcome.valueOf(node.get("outcome").asText()),
            Optional.ofNullable(node.has(REASON_KEY)
                ? node.get(REASON_KEY).asText()
                : null)));
      }
    } catch (com.fasterxml.jackson.core.JsonProcessingException failure) {
      throw new IllegalStateException("Ações gravadas inválidas", failure);
    }
    return results;
  }

  @DynamoDbPartitionKey
  public String getPk() {
    return pk;
  }

  public void setPk(String pk) {
    this.pk = pk;
  }

  @DynamoDbSortKey
  public String getSk() {
    return sk;
  }

  public void setSk(String sk) {
    this.sk = sk;
  }

  public String getAutomationId() {
    return automationId;
  }

  public void setAutomationId(String automationId) {
    this.automationId = automationId;
  }

  public String getEventId() {
    return eventId;
  }

  public void setEventId(String eventId) {
    this.eventId = eventId;
  }

  public String getEventType() {
    return eventType;
  }

  public void setEventType(String eventType) {
    this.eventType = eventType;
  }

  public Integer getDepth() {
    return depth;
  }

  public void setDepth(Integer depth) {
    this.depth = depth;
  }

  public String getAt() {
    return at;
  }

  public void setAt(String at) {
    this.at = at;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  public String getReason() {
    return reason;
  }

  public void setReason(String reason) {
    this.reason = reason;
  }

  public String getDetail() {
    return detail;
  }

  public void setDetail(String detail) {
    this.detail = detail;
  }

  public String getActions() {
    return actions;
  }

  public void setActions(String actions) {
    this.actions = actions;
  }

  public Long getExpiresAt() {
    return expiresAt;
  }

  public void setExpiresAt(Long expiresAt) {
    this.expiresAt = expiresAt;
  }
}
