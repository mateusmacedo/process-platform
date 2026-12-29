package dev.processplatform.run.persistence;

import java.time.Instant;
import java.util.Map;

import dev.processplatform.outbox.IdempotencyRecord;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O recibo da chave do contexto numa execução: o hash do pedido, o desfecho,
 * a imagem da execução que o comando gravou e a expiração, que o TTL do
 * DynamoDB lê.
 */
final class ReceiptItem {

  private ReceiptItem() {
  }

  static Map<String, AttributeValue> of(WorkspaceId workspace, RunId run,
      CommandContext context, Outcome outcome,
      Map<String, AttributeValue> image, Instant expiresAt) {
    return IdempotencyRecord.item(
        RunTable.keyOf(
            RunTable.receipt(workspace, context.actor(), context.key()),
            RunTable.receiptOf(run)),
        context.requestHash(), outcome.name(), image, expiresAt);
  }

  static boolean expired(Map<String, AttributeValue> item, Instant now) {
    return IdempotencyRecord.expired(item, now);
  }

  static Receipt toReceipt(Map<String, AttributeValue> item) {
    return new Receipt(IdempotencyRecord.requestHash(item),
        Outcome.valueOf(IdempotencyRecord.outcome(item)),
        RunItem.toRun(IdempotencyRecord.keptResult(item)));
  }
}
