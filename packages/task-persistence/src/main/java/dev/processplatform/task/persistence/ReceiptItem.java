package dev.processplatform.task.persistence;

import java.time.Instant;
import java.util.Map;

import dev.processplatform.outbox.IdempotencyRecord;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.RunId;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O recibo da chave do contexto numa tarefa, ou no registro do controle da
 * execução: o hash do pedido, o desfecho, a imagem do item que o comando
 * gravou e a expiração, que o TTL do DynamoDB lê.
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

  /** O recibo da chave do contexto no registro do controle da execução. */
  static Map<String, AttributeValue> ofRun(WorkspaceId workspace, RunId run,
      CommandContext context, Map<String, AttributeValue> image,
      Instant expiresAt) {
    return IdempotencyRecord.item(keyOfRun(workspace, context, run),
        context.requestHash(), Outcome.CHANGED.name(), image, expiresAt);
  }

  static Map<String, AttributeValue> keyOfRun(WorkspaceId workspace,
      CommandContext context, RunId run) {
    return TaskTable.keyOf(
        TaskTable.receipt(workspace, context.actor(), context.key()),
        TaskTable.runSortKey(run));
  }

  static boolean expired(Map<String, AttributeValue> item, Instant now) {
    return IdempotencyRecord.expired(item, now);
  }

  static Receipt toReceipt(Map<String, AttributeValue> item) {
    return new Receipt(IdempotencyRecord.requestHash(item),
        Outcome.valueOf(IdempotencyRecord.outcome(item)),
        TaskItem.toTask(IdempotencyRecord.keptResult(item)));
  }
}
