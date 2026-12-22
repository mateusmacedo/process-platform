package dev.processplatform.board.persistence;

import java.time.Instant;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.CardActivity;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.ChainLink;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/**
 * NOTE: o registro do histórico fica na partição do cartão, com a chave pelo
 * instante do fato e pelo {@code eventId}, sem expiração (ADR 0037). Ele leva
 * o autor, o instante, o {@code type}, o corpo do fato em texto JSON, a
 * correlação e a causa, as mesmas do evento da outbox.
 */
@DynamoDbBean
public class ActivityItem {

  private String pk;
  private String sk;
  private String eventId;
  private String type;
  private String actor;
  private String occurredAt;
  private String correlationId;
  private String causationId;
  private String body;
  private String automationId;
  private String automationName;
  private Integer automationDepth;

  static ActivityItem of(WorkspaceId workspace, CardId card,
      CardActivity activity) {
    ActivityItem item = new ActivityItem();
    item.pk = BoardTable.card(workspace, card);
    item.sk = BoardTable.activity(activity.occurredAt(), activity.eventId());
    item.eventId = activity.eventId();
    item.type = activity.type();
    item.actor = activity.actor();
    item.occurredAt = activity.occurredAt().toString();
    item.correlationId = activity.correlationId();
    item.causationId = activity.causationId().orElse(null);
    item.body = activity.body();
    activity.automation().ifPresent(chain -> {
      item.automationId = chain.automationId();
      item.automationName = chain.automationName();
      item.automationDepth = chain.depth();
    });
    return item;
  }

  CardActivity toActivity() {
    Optional<ChainLink> automation = automationId == null
        ? Optional.empty()
        : Optional.of(new ChainLink(automationDepth, automationId,
            automationName));
    return new CardActivity(eventId, type, actor, Instant.parse(occurredAt),
        correlationId, Optional.ofNullable(causationId), body, automation);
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

  public String getEventId() {
    return eventId;
  }

  public void setEventId(String eventId) {
    this.eventId = eventId;
  }

  public String getType() {
    return type;
  }

  public void setType(String type) {
    this.type = type;
  }

  public String getActor() {
    return actor;
  }

  public void setActor(String actor) {
    this.actor = actor;
  }

  public String getOccurredAt() {
    return occurredAt;
  }

  public void setOccurredAt(String occurredAt) {
    this.occurredAt = occurredAt;
  }

  public String getCorrelationId() {
    return correlationId;
  }

  public void setCorrelationId(String correlationId) {
    this.correlationId = correlationId;
  }

  public String getCausationId() {
    return causationId;
  }

  public void setCausationId(String causationId) {
    this.causationId = causationId;
  }

  public String getBody() {
    return body;
  }

  public void setBody(String body) {
    this.body = body;
  }

  public String getAutomationId() {
    return automationId;
  }

  public void setAutomationId(String automationId) {
    this.automationId = automationId;
  }

  public String getAutomationName() {
    return automationName;
  }

  public void setAutomationName(String automationName) {
    this.automationName = automationName;
  }

  public Integer getAutomationDepth() {
    return automationDepth;
  }

  public void setAutomationDepth(Integer automationDepth) {
    this.automationDepth = automationDepth;
  }
}
