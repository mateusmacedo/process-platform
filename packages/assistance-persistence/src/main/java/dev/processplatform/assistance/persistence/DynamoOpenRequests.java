package dev.processplatform.assistance.persistence;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.core.type.TypeReference;
import dev.processplatform.assistance.core.domain.model.OpenRequests;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.OpenRequestStore;
import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.WriteDisputeLines;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;

/** Os pedidos abertos no DynamoDB, um item por pessoa e espaço. */
@ApplicationScoped
public class DynamoOpenRequests implements OpenRequestStore {

  private static final Logger LOG = Logger
      .getLogger(DynamoOpenRequests.class);
  private static final String DEADLINES = "deadlines";
  private static final String VERSION = "version";
  private static final TypeReference<Map<String, String>> TEXTS = new TypeReference<>() {
  };

  private final DynamoDbAsyncClient dynamo;
  private final TableName table;
  private final Clock clock;
  private final WriteDisputeLines disputes;

  @Inject
  public DynamoOpenRequests(DynamoDbAsyncClient dynamo, TableName table,
      Clock clock) {
    this(dynamo, table, clock, WriteDisputeLines.ofThisApplication());
  }

  DynamoOpenRequests(DynamoDbAsyncClient dynamo, TableName table, Clock clock,
      WriteDisputeLines disputes) {
    this.dynamo = dynamo;
    this.table = table;
    this.clock = clock;
    this.disputes = disputes;
  }

  @Override
  public Uni<OpenRequests> of(WorkspaceId workspace, PersonId person) {
    GetItemRequest request = GetItemRequest.builder().tableName(table.value())
        .key(AssistanceTable.openKey(workspace, person)).consistentRead(true)
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? toRequests(response.item())
            : OpenRequests.none());
  }

  @Override
  public Uni<Boolean> save(WorkspaceId workspace, PersonId person,
      OpenRequests changed) {
    PutItemRequest.Builder request = PutItemRequest.builder()
        .tableName(table.value()).item(itemOf(workspace, person, changed));
    long previous = changed.version() - 1;
    if (previous == 0) {
      request.conditionExpression("attribute_not_exists(pk)");
    } else {
      request.conditionExpression("#version = :previous")
          .expressionAttributeNames(Map.of("#version", VERSION))
          .expressionAttributeValues(
              Map.of(":previous", AssistanceTable.number(previous)));
    }
    return Uni.createFrom()
        .completionStage(() -> dynamo.putItem(request.build()))
        .replaceWith(Boolean.TRUE)
        .onFailure(ConditionalCheckFailedException.class)
        .recoverWithItem(Boolean.FALSE);
  }

  @Override
  public void gaveUp(WorkspaceId workspace, SuggestionId suggestion,
      int attempts) {
    disputes.ended(Map.of(LogContext.WORKSPACE_ID, workspace.value(),
        LogContext.SUGGESTION_ID, suggestion.value()), attempts, true);
  }

  @Override
  public void keptUntilDeadline(WorkspaceId workspace, SuggestionId suggestion,
      Throwable cause) {
    LOG.warnf(cause, "suggestion_slot_kept %s=%s %s=%s",
        LogContext.WORKSPACE_ID, workspace.value(), LogContext.SUGGESTION_ID,
        suggestion.value());
  }

  private Map<String, AttributeValue> itemOf(WorkspaceId workspace,
      PersonId person, OpenRequests requests) {
    Map<String, AttributeValue> item = new HashMap<>(
        AssistanceTable.openKey(workspace, person));
    Map<String, String> deadlines = new LinkedHashMap<>();
    Instant last = clock.instant();
    for (Map.Entry<SuggestionId, Instant> open : requests.deadlines()
        .entrySet()) {
      deadlines.put(open.getKey().value(), open.getValue().toString());
      if (open.getValue().isAfter(last)) {
        last = open.getValue();
      }
    }
    item.put(AssistanceTable.TYPE, AssistanceTable.text("assistance-open"));
    item.put(DEADLINES, AssistanceTable.text(JsonText.write(deadlines)));
    item.put(VERSION, AssistanceTable.number(requests.version()));
    item.put(AssistanceTable.TTL, AssistanceTable.number(
        last.plus(AssistanceTable.SUGGESTION_RETENTION).getEpochSecond()));
    return item;
  }

  private static OpenRequests toRequests(Map<String, AttributeValue> item) {
    Map<SuggestionId, Instant> deadlines = new HashMap<>();
    JsonText.read(item.get(DEADLINES).s(), TEXTS).forEach((id, deadline) -> {
      deadlines.put(new SuggestionId(id), Instant.parse(deadline));
    });
    return new OpenRequests(deadlines,
        Long.parseLong(item.get(VERSION).n()));
  }
}
