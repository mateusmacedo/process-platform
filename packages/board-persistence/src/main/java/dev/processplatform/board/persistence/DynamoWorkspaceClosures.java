package dev.processplatform.board.persistence;

import java.util.Map;

import dev.processplatform.board.core.domain.model.WorkspaceClosure;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.WorkspaceClosures;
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

  private static final String CLOSED = "CLOSED";

  private final DynamoDbAsyncClient dynamo;
  private final String table;

  public DynamoWorkspaceClosures(DynamoDbAsyncClient dynamo,
      TableName tableName) {
    this.dynamo = dynamo;
    this.table = tableName.value();
  }

  @Override
  public Uni<Void> markClosed(WorkspaceClosure closure) {
    Map<String, AttributeValue> key = key(closure.workspace());
    PutItemRequest request = PutItemRequest.builder()
        .tableName(table)
        .item(Map.of("pk", key.get("pk"), "sk", key.get("sk"),
            "closedAt", text(closure.closedAt().toString()),
            "eventId", text(closure.eventId())))
        .conditionExpression("attribute_not_exists(pk)")
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.putItem(request))
        .replaceWithVoid()
        .onFailure(ConditionalCheckFailedException.class)
        .recoverWithNull();
  }

  @Override
  public Uni<Boolean> isClosed(WorkspaceId workspace) {
    GetItemRequest request = GetItemRequest.builder()
        .tableName(table)
        .key(key(workspace))
        .consistentRead(true)
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(GetItemResponse::hasItem);
  }

  static Map<String, AttributeValue> key(WorkspaceId workspace) {
    return Map.of("pk", text("WS#" + workspace.value() + "#" + CLOSED), "sk",
        text(CLOSED));
  }

  private static AttributeValue text(String value) {
    return AttributeValue.fromS(value);
  }
}
