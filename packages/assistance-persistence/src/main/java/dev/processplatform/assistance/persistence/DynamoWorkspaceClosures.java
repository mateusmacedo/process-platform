package dev.processplatform.assistance.persistence;

import java.util.HashMap;
import java.util.Map;

import dev.processplatform.assistance.core.domain.model.WorkspaceClosure;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.WorkspaceClosures;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;

/**
 * A marca de workspace excluído, numa partição própria do workspace. Sem TTL: a
 * exclusão não se desfaz (ADR 0046).
 */
@ApplicationScoped
public class DynamoWorkspaceClosures implements WorkspaceClosures {

  private final DynamoDbAsyncClient dynamo;
  private final TableName table;

  public DynamoWorkspaceClosures(DynamoDbAsyncClient dynamo, TableName table) {
    this.dynamo = dynamo;
    this.table = table;
  }

  @Override
  public Uni<Void> markClosed(WorkspaceClosure closure) {
    Map<String, AttributeValue> item = new HashMap<>(
        AssistanceTable.closedKey(closure.workspace()));
    item.put("closedAt", AssistanceTable.instant(closure.closedAt()));
    item.put("eventId", AssistanceTable.text(closure.eventId()));
    PutItemRequest request = PutItemRequest.builder().tableName(table.value())
        .item(item).conditionExpression("attribute_not_exists(pk)").build();
    return Uni.createFrom().completionStage(() -> dynamo.putItem(request))
        .replaceWithVoid().onFailure(ConditionalCheckFailedException.class)
        .recoverWithNull();
  }

  @Override
  public Uni<Boolean> isClosed(WorkspaceId workspace) {
    GetItemRequest request = GetItemRequest.builder().tableName(table.value())
        .key(AssistanceTable.closedKey(workspace)).consistentRead(true)
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(GetItemResponse::hasItem);
  }
}
