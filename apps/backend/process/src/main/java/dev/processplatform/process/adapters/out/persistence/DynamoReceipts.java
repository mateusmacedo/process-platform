package dev.processplatform.process.adapters.out.persistence;

import java.time.Clock;
import java.util.Map;

import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.PersonId;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.SampleSet;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.CommandReceipts;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * Lê o recibo da chave com leitura forte; o recibo vencido não vale, ainda
 * que o TTL do DynamoDB não o tenha apagado (ADR 0032).
 */
@ApplicationScoped
public class DynamoReceipts implements CommandReceipts {

  private static final String IN_USE = "A chave de idempotência já tem um"
      + " resultado.";

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final Clock clock;

  DynamoReceipts(DynamoDbAsyncClient dynamo, TableName table, Clock clock) {
    this.dynamo = dynamo;
    this.table = table.value();
    this.clock = clock;
  }

  @Override
  public Uni<Receipt> find(ReceiptScope scope) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(ProcessTable.keyOf(partitionOf(scope),
            ProcessTable.RECEIPT_SORT_KEY))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            && !ReceiptItems.expired(response.item(), clock.instant())
                ? ReceiptItems.toReceipt(response.item())
                : null);
  }

  @Override
  public Uni<Void> save(WorkspaceId workspace, CommandContext context,
      Object result) {
    TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
        .transactItems(item(workspace, context, imageOf(result))).build();
    return Uni.createFrom()
        .completionStage(() -> dynamo.transactWriteItems(request))
        .replaceWithVoid().onFailure(TransactionCanceledException.class)
        .transform(canceled -> ProcessError.conflict(IN_USE));
  }

  /** O item do recibo, para entrar na transação de um comando. */
  TransactWriteItem item(WorkspaceId workspace, CommandContext context,
      Map<String, AttributeValue> image) {
    return ReceiptItems.write(table, workspace, context, image,
        clock.instant());
  }

  /** NOTE: o dono é {@code workspace/pessoa}; o workspace não tem barra. */
  private static String partitionOf(ReceiptScope scope) {
    int separator = scope.owner().indexOf('/');
    return ProcessTable.receipt(
        new WorkspaceId(scope.owner().substring(0, separator)),
        new PersonId(scope.owner().substring(separator + 1)), scope.key());
  }

  private static Map<String, AttributeValue> imageOf(Object result) {
    if (result instanceof ProcessSummary summary) {
      return ProcessItems.definition(summary, summary.definition().revision());
    }
    if (result instanceof Connection connection) {
      return ConnectionItems.connection(connection);
    }
    if (result instanceof Partner partner) {
      return PartnerItems.partner(partner);
    }
    if (result instanceof SampleSet set) {
      return SampleSetItems.summary(set);
    }
    return Map.of();
  }
}
