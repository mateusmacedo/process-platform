package dev.processplatform.run.persistence;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

import dev.processplatform.outbox.ChangeLog;
import dev.processplatform.outbox.TransactionActions;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: o ponto único que completa a transação de uma gravação da execução
 * (ADR 0032 e ADR 0040). Depois do item da execução vêm o recibo da chave do
 * contexto, com a condição de ainda não existir na execução, e, por fato, um
 * evento de outbox e um registro da linha do tempo, com o mesmo
 * {@code eventId} e a condição de não existir. O que passa do limite de ações
 * sai antes ({@link FittedWrites}). Quando a condição do recibo é
 * a que falha, a mesma chave já gravou: o mesmo pedido recebe a execução como
 * ela a gravou, e um pedido diferente, {@code idempotency_key_reused}.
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
  private static final String KEY_REUSED = "A chave de idempotência já foi"
      + " usada em outro pedido.";
  private static final Duration CONFLICT_BACKOFF = Duration.ofMillis(50);
  private static final Duration CONFLICT_MAX_BACKOFF = Duration.ofMillis(400);
  private static final int CONFLICT_RETRIES = 3;
  private static final String DISPUTED = "Outro pedido mudava a execução"
      + " ao mesmo tempo. Recarregue e tente de novo.";

  /**
   * O que a gravação leva além do item da execução: os fatos, a revisão que
   * ela cria, o desfecho e a imagem do item, que o recibo guarda.
   */
  record Written(WorkspaceId workspace, RunId run, CommandContext context,
      List<RunFact> facts, Revision version, Outcome outcome,
      Map<String, AttributeValue> image) {

    Written {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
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
   * NOTE: emite a execução gravada, da imagem desta transação ou do recibo de
   * quem gravou antes com a mesma chave e o mesmo pedido. A recusa do item da
   * execução é a de {@code refusal}.
   */
  Uni<ProcessRun> commit(List<TransactWriteItem> aggregate, Written written,
      Supplier<RunError> refusal) {
    FittedWrites writes = FittedWrites.of(aggregate, records(written));
    return settled(before(writes).chain(() -> write(writes.run())), writes,
        written, canceled -> refusal.get());
  }

  /**
   * Como {@link #commit}, e só enquanto o workspace não tem a marca de excluído.
   *
   * <p>
   * WHY: a conferência trava o item da marca, e duas gravações simultâneas do
   * mesmo workspace podem se cancelar por esse item. O cancelamento não grava
   * nada, então a transação é repetida. A marca ausente entra como o último
   * item, que conta no corte do {@link FittedWrites}.
   */
  Uni<ProcessRun> commitWhileOpen(List<TransactWriteItem> aggregate,
      Written written, Supplier<RunError> refusal) {
    List<TransactWriteItem> records = new ArrayList<>(records(written));
    records.add(openWorkspace(written.workspace()));
    FittedWrites writes = FittedWrites.of(aggregate, records);
    int markAction = writes.run().size() - 1;
    Uni<Void> attempt = before(writes).chain(() -> write(writes.run())
        .onFailure(failure -> markDisputed(failure, markAction))
        .retry().withBackOff(CONFLICT_BACKOFF, CONFLICT_MAX_BACKOFF)
        .atMost(CONFLICT_RETRIES));
    return settled(attempt, writes, written,
        canceled -> TransactionActions.refusedAt(canceled, markAction)
            ? RunError.workspaceDeleted()
            : refusal.get());
  }

  private Uni<Void> before(FittedWrites writes) {
    Uni<Void> early = Uni.createFrom().voidItem();
    for (List<TransactWriteItem> transaction : writes.before()) {
      early = early.chain(() -> write(transaction));
    }
    return early;
  }

  private Uni<ProcessRun> settled(Uni<Void> attempt, FittedWrites writes,
      Written written,
      Function<TransactionCanceledException, RunError> refusal) {
    return attempt.map(done -> RunItem.toRun(written.image()))
        .onFailure(TransactionCanceledException.class)
        .recoverWithUni(failure -> settle(
            (TransactionCanceledException) failure, writes.receipt(), written,
            refusal));
  }

  private TransactWriteItem openWorkspace(WorkspaceId workspace) {
    return TransactWriteItem.builder()
        .conditionCheck(check -> check.tableName(table)
            .key(DynamoWorkspaceClosures.key(workspace))
            .conditionExpression("attribute_not_exists(pk)"))
        .build();
  }

  private static boolean markDisputed(Throwable failure, int markAction) {
    return failure instanceof TransactionCanceledException canceled
        && markAction < canceled.cancellationReasons().size()
        && "TransactionConflict"
            .equals(canceled.cancellationReasons().get(markAction).code());
  }

  private Uni<Void> write(List<TransactWriteItem> actions) {
    TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
        .transactItems(actions).build();
    return Uni.createFrom()
        .completionStage(() -> dynamo.transactWriteItems(request))
        .replaceWithVoid();
  }

  private List<TransactWriteItem> records(Written written) {
    Instant now = clock.instant();
    WorkspaceId workspace = written.workspace();
    List<TransactWriteItem> actions = new ArrayList<>();
    actions.add(TransactionActions.putIfAbsentOrExpired(table,
        ReceiptItem.of(workspace, written.run(), written.context(),
            written.outcome(), written.image(), now.plus(RECEIPT_LIFETIME)),
        now));
    List<RunFact> facts = written.facts();
    var state = RunItem.toRun(written.image());
    ChangeLog.Entry change = OutboxItem.changeOf(state);
    for (int position = 0; position < facts.size(); position++) {
      actions.add(TransactionActions.putIfAbsent(table,
          OutboxItem.of(workspace, facts.get(position),
              eventIdOf(written, position), written.version(),
              new OutboxItem.Lineage(written.context(), state.chain()), now,
              change)));
    }
    for (int position = 0; position < facts.size(); position++) {
      actions.add(TransactionActions.putIfAbsent(table,
          TimelineItem.of(workspace, written.run(), facts.get(position),
              eventIdOf(written, position), written.version(), position,
              written.context())));
    }
    return actions;
  }

  private static String eventIdOf(Written written, int position) {
    return OutboxItem.eventId(written.workspace(), written.run().value(),
        written.version(), position);
  }

  /**
   * WHY: a transação que encontra outra em curso nos mesmos itens volta com
   * {@code TransactionConflict}, sem a condição conferida; é a mesma disputa
   * da revisão velha, e o caso de uso lê de novo e tenta outra vez.
   */
  private Uni<ProcessRun> settle(TransactionCanceledException canceled,
      int receiptAction, Written written,
      Function<TransactionCanceledException, RunError> refusal) {
    if (!TransactionActions.refusedAt(canceled, receiptAction)) {
      return Uni.createFrom().failure(disputedOr(canceled, refusal));
    }
    CommandContext context = written.context();
    return receipts
        .find(written.workspace(), context.actor(), context.key(),
            written.run())
        .map(receipt -> sameRequest(receipt, context, canceled));
  }

  private static RunError disputedOr(TransactionCanceledException canceled,
      Function<TransactionCanceledException, RunError> refusal) {
    if (TransactionActions.disputed(canceled)) {
      return RunError.conflict(DISPUTED);
    }
    return refusal.apply(canceled);
  }

  private static ProcessRun sameRequest(Receipt receipt,
      CommandContext context, TransactionCanceledException canceled) {
    if (receipt == null) {
      throw canceled;
    }
    if (!receipt.answers(context.requestHash())) {
      throw RunError.idempotencyKeyReused(KEY_REUSED);
    }
    return receipt.result();
  }
}
