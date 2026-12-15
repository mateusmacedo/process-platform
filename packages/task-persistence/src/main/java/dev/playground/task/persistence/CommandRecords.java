package dev.playground.task.persistence;

import dev.playground.task.core.TaskError;
import dev.playground.task.core.domain.model.CommandContext;
import dev.playground.task.core.domain.model.HumanTask;
import dev.playground.task.core.domain.model.Revision;
import dev.playground.task.core.domain.model.TaskFact;
import dev.playground.task.core.domain.model.TaskId;
import dev.playground.task.core.domain.model.WorkspaceId;
import dev.playground.outbox.ChangeLog;
import dev.playground.outbox.TransactionActions;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: o ponto único que completa a transação de uma gravação da tarefa (ADR
 * 0032). Depois dos itens da tarefa vêm o recibo da chave do contexto, com a
 * condição de ainda não existir na tarefa, e, por fato, um evento de outbox,
 * com o recurso e o escopo do registro de mudanças, e um registro do
 * histórico da tarefa, com o mesmo {@code eventId} (ADR 0045), os dois com a
 * condição de não existir. Quando a condição do recibo é a que falha, a
 * mesma chave já gravou nessa tarefa: o mesmo pedido recebe a tarefa como ela
 * a gravou, e um pedido diferente, {@code idempotency_key_reused}.
 */
@ApplicationScoped
public class CommandRecords {

  static final Duration RECEIPT_LIFETIME = Duration.ofHours(24);
  static final Duration OUTBOX_LIFETIME = Duration.ofDays(7);
  private static final String KEY_REUSED = "A chave de idempotência já foi"
      + " usada em outro pedido.";
  private static final String DISPUTED = "Outro pedido mudava a tarefa"
      + " ao mesmo tempo. Recarregue e tente de novo.";

  /**
   * O que a gravação leva além dos itens da tarefa: os fatos, a revisão que
   * ela cria, o desfecho e a imagem do item, que o recibo guarda.
   */
  record Written(WorkspaceId workspace, TaskId task, CommandContext context,
      List<TaskFact> facts, Revision version, Outcome outcome,
      Map<String, AttributeValue> image) {

    Written {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(task, "task");
      Objects.requireNonNull(context, "context");
      facts = List.copyOf(facts);
      Objects.requireNonNull(version, "version");
      Objects.requireNonNull(outcome, "outcome");
      image = Map.copyOf(image);
    }
  }

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final Receipts receipts;
  private final Clock clock;

  public CommandRecords(DynamoDbAsyncClient dynamo, TableName tableName,
      Receipts receipts, Clock clock) {
    this.dynamo = dynamo;
    this.table = tableName.value();
    this.receipts = receipts;
    this.clock = clock;
  }

  /**
   * NOTE: emite a tarefa gravada, da imagem desta transação ou do recibo de
   * quem gravou antes com a mesma chave e o mesmo pedido. A recusa dos itens
   * da tarefa é a de {@code refusal}.
   */
  Uni<HumanTask> commit(List<TransactWriteItem> aggregate, Written written,
      Supplier<TaskError> refusal) {
    List<TransactWriteItem> actions = new ArrayList<>(aggregate);
    int receiptAction = actions.size();
    actions.addAll(records(written));
    TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
        .transactItems(actions).build();
    return Uni.createFrom()
        .completionStage(() -> dynamo.transactWriteItems(request))
        .map(done -> TaskItem.toTask(written.image()))
        .onFailure(TransactionCanceledException.class)
        .recoverWithUni(
            failure -> settle(failure, receiptAction, written, refusal));
  }

  private List<TransactWriteItem> records(Written written) {
    Instant now = clock.instant();
    WorkspaceId workspace = written.workspace();
    List<TransactWriteItem> actions = new ArrayList<>();
    actions.add(TransactionActions.putIfAbsentOrExpired(table,
        ReceiptItem.of(workspace, written.task(), written.context(),
            written.outcome(), written.image(), now.plus(RECEIPT_LIFETIME)),
        now));
    List<TaskFact> facts = written.facts();
    ChangeLog.Entry change = OutboxItem
        .changeOf(TaskItem.toTask(written.image()));
    for (int position = 0; position < facts.size(); position++) {
      actions.add(TransactionActions.putIfAbsent(table,
          OutboxItem.of(workspace, facts.get(position),
              eventIdOf(written, position), written.version(),
              written.context(), now, now.plus(OUTBOX_LIFETIME), change)));
    }
    for (int position = 0; position < facts.size(); position++) {
      actions.add(TransactionActions.putIfAbsent(table,
          TaskActivityItem.of(workspace, written.task(), facts.get(position),
              eventIdOf(written, position), written.context())));
    }
    return actions;
  }

  private static String eventIdOf(Written written, int position) {
    return OutboxItem.eventId(written.workspace(), written.task().value(),
        written.version(), position);
  }

  /**
   * WHY: a transação que encontra outra em curso nos mesmos itens volta com
   * {@code TransactionConflict}, sem a condição conferida; é a mesma disputa
   * da revisão velha, e o caso de uso lê de novo e tenta outra vez.
   */
  private Uni<HumanTask> settle(TransactionCanceledException canceled,
      int receiptAction, Written written, Supplier<TaskError> refusal) {
    if (!TransactionActions.refusedAt(canceled, receiptAction)) {
      return Uni.createFrom().failure(disputedOr(canceled, refusal));
    }
    CommandContext context = written.context();
    return receipts
        .find(written.workspace(), context.actor(), context.key(),
            written.task())
        .map(receipt -> sameRequest(receipt, context, canceled));
  }

  private static TaskError disputedOr(TransactionCanceledException canceled,
      Supplier<TaskError> refusal) {
    if (TransactionActions.disputed(canceled)) {
      return TaskError.conflict(DISPUTED);
    }
    return refusal.get();
  }

  private static HumanTask sameRequest(Receipt receipt,
      CommandContext context, TransactionCanceledException canceled) {
    if (receipt == null) {
      throw canceled;
    }
    if (!receipt.answers(context.requestHash())) {
      throw TaskError.idempotencyKeyReused(KEY_REUSED);
    }
    return receipt.result();
  }
}
