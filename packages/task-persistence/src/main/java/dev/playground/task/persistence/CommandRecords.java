package dev.playground.task.persistence;

import dev.playground.task.core.TaskError;
import dev.playground.task.core.domain.model.CommandContext;
import dev.playground.task.core.domain.model.HumanTask;
import dev.playground.task.core.domain.model.Revision;
import dev.playground.task.core.domain.model.RunStatus;
import dev.playground.task.core.domain.model.TaskFact;
import dev.playground.task.core.domain.model.TaskId;
import dev.playground.task.core.domain.model.WorkspaceId;
import dev.playground.outbox.ChangeLog;
import dev.playground.outbox.IdempotencyRecord;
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
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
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
 * a gravou, e um pedido diferente, {@code idempotency_key_reused}. As guardas,
 * que só conferem outro item, vão por último. O registro do controle da
 * execução grava do mesmo jeito, com o recibo dele e sem fatos.
 */
@ApplicationScoped
public class CommandRecords {

  /**
   * WHY: o recibo é a deduplicação da mensagem pelo {@code eventId} (ADR
   * 0032), e a mensagem pode voltar da DLQ pelo reprocessamento: até 4 dias
   * na fila de entrada, 14 na DLQ e mais 4 na fila depois do redrive; os 30
   * dias cobrem os 22 com folga, para o reprocessamento não aplicar de novo o
   * que já foi aplicado.
   */
  static final Duration RECEIPT_LIFETIME = Duration.ofDays(30);
  static final Duration OUTBOX_LIFETIME = Duration.ofDays(7);
  private static final String KEY_REUSED = "A chave de idempotência já foi"
      + " usada em outro pedido.";
  private static final String DISPUTED = "Outro pedido mudava a tarefa"
      + " ao mesmo tempo. Recarregue e tente de novo.";
  private static final int RUN_RECEIPT_ACTION = 1;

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

  /**
   * Uma gravação que só confere outro item na mesma transação, e o erro de
   * quando a condição dela falha.
   */
  record Guard(TransactWriteItem action, Supplier<TaskError> refusal) {

    Guard {
      Objects.requireNonNull(action, "action");
      Objects.requireNonNull(refusal, "refusal");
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
    return commit(aggregate, written, List.of(), refusal);
  }

  /** A gravação com as guardas depois do recibo e da outbox. */
  Uni<HumanTask> commit(List<TransactWriteItem> aggregate, Written written,
      List<Guard> guards, Supplier<TaskError> refusal) {
    List<TransactWriteItem> actions = new ArrayList<>(aggregate);
    int receiptAction = actions.size();
    actions.addAll(records(written));
    int firstGuard = actions.size();
    for (Guard guard : guards) {
      actions.add(guard.action());
    }
    TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
        .transactItems(actions).build();
    return Uni.createFrom()
        .completionStage(() -> dynamo.transactWriteItems(request))
        .map(done -> TaskItem.toTask(written.image()))
        .onFailure(TransactionCanceledException.class)
        .recoverWithUni(failure -> settle(failure, receiptAction, written,
            refusalOf(failure, firstGuard, guards, refusal)));
  }

  /**
   * NOTE: grava o registro do controle da execução sobre a revisão lida e o
   * recibo da chave do contexto nele, numa só transação, e emite o registro
   * com a revisão nova; o mesmo pedido que já o gravou recebe o registro como
   * ele o gravou. A recusa do registro, ou a disputa com outra transação, é a
   * de {@code refusal}.
   */
  Uni<RunStatus> commitRunStatus(WorkspaceId workspace, RunStatus status,
      CommandContext context, Supplier<TaskError> refusal) {
    Instant now = clock.instant();
    Map<String, AttributeValue> image = RunStatusItem.of(workspace, status,
        status.revision().next());
    List<TransactWriteItem> actions = List.of(
        RunStatusItem.putOverRevision(table, image, status.revision()),
        TransactionActions.putIfAbsentOrExpired(table,
            ReceiptItem.ofRun(workspace, status.run(), context, image,
                now.plus(RECEIPT_LIFETIME)),
            now));
    TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
        .transactItems(actions).build();
    return Uni.createFrom()
        .completionStage(() -> dynamo.transactWriteItems(request))
        .map(done -> RunStatusItem.toStatus(image))
        .onFailure(TransactionCanceledException.class)
        .recoverWithUni(failure -> settleRunStatus(failure, workspace, status,
            context, refusal));
  }

  private static Supplier<TaskError> refusalOf(
      TransactionCanceledException canceled, int firstGuard,
      List<Guard> guards, Supplier<TaskError> refusal) {
    for (int position = 0; position < guards.size(); position++) {
      if (TransactionActions.refusedAt(canceled, firstGuard + position)) {
        return guards.get(position).refusal();
      }
    }
    return refusal;
  }

  private Uni<RunStatus> settleRunStatus(TransactionCanceledException canceled,
      WorkspaceId workspace, RunStatus status, CommandContext context,
      Supplier<TaskError> refusal) {
    if (!TransactionActions.refusedAt(canceled, RUN_RECEIPT_ACTION)) {
      return Uni.createFrom().failure(refusal.get());
    }
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(ReceiptItem.keyOfRun(workspace, context, status.run()))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> sameRunRequest(response, context, canceled));
  }

  private RunStatus sameRunRequest(GetItemResponse response,
      CommandContext context, TransactionCanceledException canceled) {
    if (!response.hasItem()
        || ReceiptItem.expired(response.item(), clock.instant())) {
      throw canceled;
    }
    Map<String, AttributeValue> receipt = response.item();
    if (!IdempotencyRecord.requestHash(receipt)
        .equals(context.requestHash())) {
      throw TaskError.idempotencyKeyReused(KEY_REUSED);
    }
    return RunStatusItem.toStatus(IdempotencyRecord.result(receipt));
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
