package dev.playground.task.persistence;

import dev.playground.task.core.domain.model.CommandContext;
import dev.playground.task.core.domain.model.TaskId;
import dev.playground.task.core.domain.model.WorkspaceId;
import dev.playground.outbox.IdempotencyRecord;
import java.time.Instant;
import java.util.Map;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O recibo da chave do contexto numa tarefa: o hash do pedido, o desfecho,
 * a imagem da tarefa que o comando gravou e a expiração, que o TTL do
 * DynamoDB lê.
 */
final class ReceiptItem {

  private ReceiptItem() {
  }

  static Map<String, AttributeValue> of(WorkspaceId workspace, TaskId task,
      CommandContext context, Outcome outcome,
      Map<String, AttributeValue> image, Instant expiresAt) {
    return IdempotencyRecord.item(
        TaskTable.keyOf(
            TaskTable.receipt(workspace, context.actor(), context.key()),
            TaskTable.taskSortKey(task)),
        context.requestHash(), outcome.name(), image, expiresAt);
  }

  static boolean expired(Map<String, AttributeValue> item, Instant now) {
    return IdempotencyRecord.expired(item, now);
  }

  static Receipt toReceipt(Map<String, AttributeValue> item) {
    return new Receipt(IdempotencyRecord.requestHash(item),
        Outcome.valueOf(IdempotencyRecord.outcome(item)),
        TaskItem.toTask(IdempotencyRecord.result(item)));
  }
}
