package dev.processplatform.integration.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.InboundIntegrations;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

/**
 * As integrações de entrada no DynamoDB. Cada escrita com recibo vai numa
 * transação com o recibo, e a condição de cada item (limite, revisão, remoção
 * marcada) é verificada pelo próprio banco.
 */
@ApplicationScoped
public class DynamoInboundIntegrations implements InboundIntegrations {

  private static final String REVISION = "#revision";
  private static final String REVISION_UNCHANGED = REVISION + " = "
      + IntegrationWrites.EXPECTED_REVISION;
  private static final String REMOVAL = "#removal";
  private static final String REMOVAL_PENDING = "removalPending";
  private static final String CLIENT_INDEX = "gsi2";

  private final DynamoDbAsyncClient dynamo;
  private final TableName table;

  public DynamoInboundIntegrations(DynamoDbAsyncClient dynamo,
      TableName table) {
    this.dynamo = dynamo;
    this.table = table;
  }

  @Override
  public Uni<List<InboundIntegration>> listIn(WorkspaceId workspace) {
    QueryRequest.Builder query = QueryRequest.builder()
        .tableName(table.value())
        .keyConditionExpression("pk = :pk AND begins_with(sk, :prefix)")
        .expressionAttributeValues(Map.of(
            ":pk", IntegrationTable.text(
                IntegrationTable.workspacePartition(workspace)),
            ":prefix", IntegrationTable.text(
                IntegrationTable.INBOUND_PREFIX)))
        .consistentRead(true);
    return IntegrationWrites.queryAll(dynamo, query)
        .map(items -> items.stream().map(InboundItems::toIntegration)
            .toList());
  }

  @Override
  public Uni<InboundIntegration> find(WorkspaceId workspace,
      IntegrationId id) {
    GetItemRequest request = GetItemRequest.builder().tableName(table.value())
        .key(IntegrationTable.key(
            IntegrationTable.workspacePartition(workspace),
            IntegrationTable.inboundSort(id)))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? InboundItems.toIntegration(response.item())
            : null);
  }

  /**
   * NOTE: o índice {@code gsi2} é eventualmente consistente e só serve para achar
   * a chave. O item é relido pela chave primária com leitura consistente, e quem
   * decide se a integração aceita mensagens é o caso de uso, sobre o item lido.
   */
  @Override
  public Uni<InboundIntegration> findByClientId(String clientId) {
    QueryRequest request = QueryRequest.builder().tableName(table.value())
        .indexName(CLIENT_INDEX)
        .keyConditionExpression("gsi2pk = :client")
        .expressionAttributeValues(Map.of(":client", IntegrationTable.text(
            InboundItems.CLIENT_PREFIX + clientId)))
        .limit(1)
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.query(request))
        .flatMap(response -> response.items().isEmpty()
            ? Uni.createFrom().<InboundIntegration>nullItem()
            : readByClient(response.items().get(0), clientId));
  }

  /**
   * WHY: a leitura consistente impede que uma cópia atrasada do índice mantenha
   * uma integração desligada, marcada para remoção ou já apagada como ativa.
   */
  private Uni<InboundIntegration> readByClient(
      Map<String, AttributeValue> indexed, String clientId) {
    GetItemRequest request = GetItemRequest.builder().tableName(table.value())
        .key(IntegrationTable.key(indexed.get(IntegrationTable.PARTITION).s(),
            indexed.get(IntegrationTable.SORT).s()))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? InboundItems.toIntegration(response.item())
            : null)
        .map(found -> found != null && clientId.equals(found.clientId())
            ? found
            : null);
  }

  /**
   * WHY: o contador do limite é atualizado na mesma transação da integração,
   * com a condição do banco. Contar antes de gravar deixaria duas criações
   * simultâneas passarem juntas do limite.
   */
  @Override
  public Uni<Void> add(InboundIntegration integration,
      IdempotencyReceipt receipt) {
    String partition = IntegrationTable.workspacePartition(
        integration.workspace());
    List<TransactWriteItem> writes = List.of(
        IntegrationWrites.counterUpdate(table.value(), partition,
            IntegrationTable.INBOUND_COUNTER_SORT, 1,
            IntegrationWrites.NOT_LIMIT_REACHED,
            Map.of(":limit", IntegrationTable.number(
                InboundIntegration.MAX_PER_WORKSPACE))),
        IntegrationWrites.put(table.value(),
            InboundItems.integration(integration),
            IntegrationWrites.RECEIPT_ABSENT, Map.of(), Map.of()),
        IntegrationWrites.receiptWrite(table.value(), receipt));
    return IntegrationWrites.transactWhileOpen(dynamo, table.value(),
        integration.workspace(), writes, Map.of(
            0, IntegrationError::inboundIntegrationLimitReached,
            2, IntegrationError::idempotencyKeyReused));
  }

  @Override
  public Uni<Void> change(InboundIntegration integration,
      long expectedRevision, IdempotencyReceipt receipt) {
    List<TransactWriteItem> writes = List.of(
        IntegrationWrites.put(table.value(),
            InboundItems.integration(integration),
            REVISION_UNCHANGED + " AND " + REMOVAL + " = :notMarked",
            Map.of(REVISION, IntegrationWrites.REVISION_ATTRIBUTE, REMOVAL,
                REMOVAL_PENDING),
            Map.of(IntegrationWrites.EXPECTED_REVISION,
                IntegrationTable.number(expectedRevision),
                ":notMarked", AttributeValue.builder().bool(false).build())),
        IntegrationWrites.receiptWrite(table.value(), receipt));
    return IntegrationWrites.transactWhileOpen(dynamo, table.value(),
        integration.workspace(), writes, Map.of(
            0, IntegrationError::preconditionFailed,
            1, IntegrationError::idempotencyKeyReused));
  }

  @Override
  public Uni<Void> markRemoval(InboundIntegration integration,
      long expectedRevision) {
    UpdateItemRequest request = UpdateItemRequest.builder()
        .tableName(table.value())
        .key(IntegrationTable.key(
            IntegrationTable.workspacePartition(integration.workspace()),
            IntegrationTable.inboundSort(integration.id())))
        .updateExpression("SET " + REMOVAL + " = :marked")
        .conditionExpression("attribute_exists(pk) AND " + REVISION_UNCHANGED)
        .expressionAttributeNames(Map.of(REMOVAL, REMOVAL_PENDING,
            REVISION, IntegrationWrites.REVISION_ATTRIBUTE))
        .expressionAttributeValues(Map.of(
            ":marked", AttributeValue.builder().bool(true).build(),
            IntegrationWrites.EXPECTED_REVISION,
            IntegrationTable.number(expectedRevision)))
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.updateItem(request))
        .replaceWithVoid()
        .onFailure(ConditionalCheckFailedException.class)
        .transform(failure -> IntegrationError.preconditionFailed());
  }

  /**
   * WHY: a condição é só a revisão, sem a da marca, porque o desligamento pela
   * exclusão do workspace é gravado depois dela.
   */
  @Override
  public Uni<Void> disable(InboundIntegration next, long expectedRevision) {
    PutItemRequest request = PutItemRequest.builder()
        .tableName(table.value())
        .item(InboundItems.integration(next))
        .conditionExpression(REVISION_UNCHANGED)
        .expressionAttributeNames(
            Map.of(REVISION, IntegrationWrites.REVISION_ATTRIBUTE))
        .expressionAttributeValues(Map.of(
            IntegrationWrites.EXPECTED_REVISION,
            IntegrationTable.number(expectedRevision)))
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.putItem(request))
        .replaceWithVoid()
        .onFailure(ConditionalCheckFailedException.class)
        .transform(failure -> IntegrationError.preconditionFailed());
  }

  @Override
  public Uni<Void> markCredentialErased(InboundIntegration expected,
      Instant at) {
    UpdateItemRequest request = UpdateItemRequest.builder()
        .tableName(table.value())
        .key(IntegrationTable.key(
            IntegrationTable.workspacePartition(expected.workspace()),
            IntegrationTable.inboundSort(expected.id())))
        .updateExpression("SET " + InboundItems.CREDENTIAL_ERASED_AT + " = :at")
        .conditionExpression(REVISION_UNCHANGED)
        .expressionAttributeNames(
            Map.of(REVISION, IntegrationWrites.REVISION_ATTRIBUTE))
        .expressionAttributeValues(Map.of(
            ":at", IntegrationTable.text(IntegrationTable.instant(at)),
            IntegrationWrites.EXPECTED_REVISION,
            IntegrationTable.number(expected.revision())))
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.updateItem(request))
        .replaceWithVoid()
        .onFailure(ConditionalCheckFailedException.class)
        .transform(failure -> IntegrationError.preconditionFailed());
  }

  /**
   * WHY: a exclusão, a baixa da vaga e o recibo andam juntos. A integração só
   * sai se estiver marcada para remoção, e o client do Cognito já foi apagado.
   */
  @Override
  public Uni<Void> remove(InboundIntegration integration,
      IdempotencyReceipt receipt) {
    String partition = IntegrationTable.workspacePartition(
        integration.workspace());
    TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
        .transactItems(
            TransactWriteItem.builder().delete(delete -> delete
                .tableName(table.value())
                .key(IntegrationTable.key(partition,
                    IntegrationTable.inboundSort(integration.id())))
                .conditionExpression(REMOVAL + " = :marked")
                .expressionAttributeNames(Map.of(REMOVAL, REMOVAL_PENDING))
                .expressionAttributeValues(Map.of(":marked",
                    AttributeValue.fromBool(true))))
                .build(),
            IntegrationWrites.counterUpdate(table.value(), partition,
                IntegrationTable.INBOUND_COUNTER_SORT, -1, null, Map.of()),
            IntegrationWrites.receiptWrite(table.value(), receipt))
        .build();
    return IntegrationWrites.transact(dynamo, request, Map.of(
        0, IntegrationError::notFound,
        2, IntegrationError::idempotencyKeyReused));
  }
}
