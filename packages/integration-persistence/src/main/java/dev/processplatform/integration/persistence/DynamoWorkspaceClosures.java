package dev.processplatform.integration.persistence;

import java.util.HashMap;
import java.util.Map;

import dev.processplatform.integration.core.domain.model.WorkspaceClosure;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.WorkspaceClosures;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;

/**
 * A marca de workspace excluído, na partição do workspace e fora dos prefixos
 * das listas. Sem TTL: a exclusão não se desfaz (ADR 0046).
 */
@ApplicationScoped
public class DynamoWorkspaceClosures implements WorkspaceClosures {

  private static final String CLOSED_SORT = "CLOSED";

  private final DynamoDbAsyncClient dynamo;
  private final TableName table;

  public DynamoWorkspaceClosures(DynamoDbAsyncClient dynamo, TableName table) {
    this.dynamo = dynamo;
    this.table = table;
  }

  @Override
  public Uni<Void> markClosed(WorkspaceClosure closure) {
    Map<String, AttributeValue> item = new HashMap<>(key(closure.workspace()));
    item.put("closedAt",
        IntegrationTable.text(IntegrationTable.instant(closure.closedAt())));
    item.put("eventId", IntegrationTable.text(closure.eventId()));
    PutItemRequest request = PutItemRequest.builder()
        .tableName(table.value())
        .item(item)
        .conditionExpression(IntegrationWrites.RECEIPT_ABSENT)
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.putItem(request))
        .replaceWithVoid()
        .onFailure(ConditionalCheckFailedException.class)
        .recoverWithNull();
  }

  @Override
  public Uni<Boolean> isClosed(WorkspaceId workspace) {
    GetItemRequest request = GetItemRequest.builder().tableName(table.value())
        .key(key(workspace))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(GetItemResponse::hasItem);
  }

  static Map<String, AttributeValue> key(WorkspaceId workspace) {
    return IntegrationTable.key(
        IntegrationTable.workspacePartition(workspace), CLOSED_SORT);
  }
}
