package dev.processplatform.integration.persistence;

import java.util.Map;
import java.util.UUID;

import dev.processplatform.integration.core.domain.model.InboundReception;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.ReceptionPage;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.InboundReceptions;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

/**
 * As recepções das integrações de entrada no DynamoDB. Cada recepção tem a
 * partição da integração e uma chave de ordenação pelo instante; a leitura é
 * paginada, da mais recente para a mais antiga.
 */
@ApplicationScoped
public class DynamoInboundReceptions implements InboundReceptions {

  private final DynamoDbAsyncClient dynamo;
  private final TableName table;

  public DynamoInboundReceptions(DynamoDbAsyncClient dynamo,
      TableName table) {
    this.dynamo = dynamo;
    this.table = table;
  }

  @Override
  public Uni<Void> save(WorkspaceId workspace, IntegrationId integration,
      InboundReception reception) {
    String partition = IntegrationTable.receptionPartition(workspace,
        integration);
    String sort = IntegrationTable.receptionSort(reception.receivedAt(),
        UUID.randomUUID().toString());
    PutItemRequest request = PutItemRequest.builder()
        .tableName(table.value())
        .item(InboundItems.reception(partition, sort, reception))
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.putItem(request))
        .replaceWithVoid();
  }

  @Override
  public Uni<ReceptionPage> latest(WorkspaceId workspace,
      IntegrationId integration, int limit, String cursor) {
    String partition = IntegrationTable.receptionPartition(workspace,
        integration);
    QueryRequest.Builder query = QueryRequest.builder()
        .tableName(table.value())
        .keyConditionExpression("pk = :pk AND begins_with(sk, :prefix)")
        .expressionAttributeValues(Map.of(
            ":pk", IntegrationTable.text(partition),
            ":prefix", IntegrationTable.text(
                IntegrationTable.RECEPTION_PREFIX)))
        .scanIndexForward(false)
        .limit(limit);
    if (cursor != null && !cursor.isEmpty()) {
      query.exclusiveStartKey(WebhookCursors.decode(cursor, partition,
          IntegrationTable.RECEPTION_PREFIX));
    }
    return Uni.createFrom().completionStage(() -> dynamo.query(query.build()))
        .map(response -> new ReceptionPage(
            response.items().stream().map(InboundItems::toReception).toList(),
            response.hasLastEvaluatedKey()
                && !response.lastEvaluatedKey().isEmpty()
                    ? WebhookCursors.encode(response.lastEvaluatedKey())
                    : null));
  }
}
