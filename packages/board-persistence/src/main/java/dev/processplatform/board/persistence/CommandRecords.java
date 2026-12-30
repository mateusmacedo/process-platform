package dev.processplatform.board.persistence;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

import com.fasterxml.jackson.annotation.JsonIgnoreType;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardActivity;
import dev.processplatform.board.core.domain.model.CardFact;
import dev.processplatform.board.core.domain.model.CardFact.RunStartRequested;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Causation;
import dev.processplatform.board.core.domain.model.ChainLink;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.Occurrence;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.RunStartPoint;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.outbox.Messages;
import dev.processplatform.outbox.OutboxEvent;
import dev.processplatform.outbox.OutboxItem;
import dev.processplatform.outbox.TransactionActions;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: o ponto único que completa a transação de um comando (ADR 0032 e ADR
 * 0037). Depois dos itens do agregado vêm o recibo da chave de idempotência,
 * com a condição de ainda não existir, um evento de outbox por fato, com o
 * recurso e o escopo do registro de mudanças ({@link ChangeEntries}, ADR
 * 0045), e, para o fato de cartão, um item de histórico com o mesmo
 * {@code eventId}, a mesma correlação e a mesma causa: as do fato, quando ele
 * as traz, ou as do comando. Quando a condição do recibo é a que falha,
 * outro pedido com a mesma chave gravou
 * antes: o mesmo pedido recebe o recibo dele, e um pedido diferente,
 * {@code idempotency_key_reused}.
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
  static final String ORIGIN = "board";
  private static final Duration CONFLICT_BACKOFF = Duration.ofMillis(50);
  private static final Duration CONFLICT_MAX_BACKOFF = Duration.ofMillis(400);
  private static final int CONFLICT_RETRIES = 3;
  private static final Messages MESSAGES = Messages.withSchemas();
  private static final String KEY_REUSED = "A chave de idempotência já foi"
      + " usada em outro pedido.";
  private static final String DISPUTED = "Outro pedido mudava os mesmos dados"
      + " ao mesmo tempo. Recarregue e tente de novo.";
  private static final ObjectMapper JSON = new ObjectMapper()
      .addMixIn(Occurrence.class, OutsideTheBody.class)
      .addMixIn(RunStartPoint.class, WithoutTheAbsent.class);
  private static final TableSchema<ActivityItem> ACTIVITY_SCHEMA = TableSchema
      .fromBean(ActivityItem.class);

  /**
   * O que o comando gravou: os fatos, a revisão nova do agregado e, para o
   * recibo, o desfecho e a imagem do item ({@code null} quando ele foi
   * apagado). {@code versions} traz a revisão nova de outro agregado da
   * mesma transação que também tem fatos, pelo id dele, e {@code boards}, o
   * quadro de cada agregado, para o escopo do registro de mudanças.
   */
  record Written(WorkspaceId workspace, CommandContext context,
      List<DomainFact> facts, Revision version, Outcome outcome,
      Map<String, AttributeValue> image, Map<String, Revision> versions,
      Map<String, BoardId> boards) {

    Written {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(context, "context");
      Objects.requireNonNull(version, "version");
      Objects.requireNonNull(outcome, "outcome");
      facts = List.copyOf(facts);
      versions = Map.copyOf(versions);
      boards = Map.copyOf(boards);
    }

    Written(WorkspaceId workspace, CommandContext context,
        List<DomainFact> facts, Revision version, Outcome outcome,
        Map<String, AttributeValue> image, Map<String, Revision> versions) {
      this(workspace, context, facts, version, outcome, image, versions,
          Map.of());
    }

    Written(WorkspaceId workspace, CommandContext context,
        List<DomainFact> facts, Revision version, Outcome outcome,
        Map<String, AttributeValue> image) {
      this(workspace, context, facts, version, outcome, image, Map.of());
    }

    /** A mesma gravação, com {@code board} nos agregados sem quadro. */
    Written on(BoardId board) {
      Map<String, BoardId> placed = new HashMap<>(boards);
      for (DomainFact fact : facts) {
        placed.putIfAbsent(fact.occurrence().aggregateId(), board);
      }
      return new Written(workspace, context, facts, version, outcome, image,
          versions, placed);
    }

    Revision versionOf(DomainFact fact) {
      return versions.getOrDefault(fact.occurrence().aggregateId(), version);
    }

    Optional<BoardId> boardOf(DomainFact fact) {
      return Optional.ofNullable(boards.get(fact.occurrence().aggregateId()));
    }
  }

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final Receipts receipts;
  private final Clock clock;
  private final Supplier<String> eventIds;

  @Inject
  public CommandRecords(DynamoDbAsyncClient dynamo, TableName tableName,
      Receipts receipts, Clock clock) {
    this(dynamo, tableName, receipts, clock,
        () -> UUID.randomUUID().toString());
  }

  CommandRecords(DynamoDbAsyncClient dynamo, TableName tableName,
      Receipts receipts, Clock clock, Supplier<String> eventIds) {
    this.dynamo = dynamo;
    this.table = tableName.value();
    this.receipts = receipts;
    this.clock = clock;
    this.eventIds = eventIds;
  }

  /**
   * NOTE: emite {@code null} quando esta transação gravou, ou o recibo de quem
   * gravou antes com a mesma chave e o mesmo pedido. A recusa dos itens do
   * agregado é traduzida por {@code refusal}.
   */
  Uni<Receipt> commit(List<TransactWriteItem> aggregate, Written written,
      Function<TransactionCanceledException, Throwable> refusal) {
    List<TransactWriteItem> actions = new ArrayList<>(aggregate);
    int receiptAction = actions.size();
    actions.addAll(records(written));
    return settled(transact(actions), receiptAction, written, refusal);
  }

  /**
   * Como {@link #commit}, e só enquanto o workspace não tem a marca de excluído.
   *
   * <p>
   * WHY: a conferência trava o item da marca, e duas gravações simultâneas do
   * mesmo workspace podem se cancelar por esse item. O cancelamento não grava
   * nada, então a transação é repetida; a disputa dos demais itens segue como
   * em {@link #commit}.
   */
  Uni<Receipt> commitWhileOpen(List<TransactWriteItem> aggregate,
      Written written,
      Function<TransactionCanceledException, Throwable> refusal) {
    List<TransactWriteItem> actions = new ArrayList<>(aggregate);
    int receiptAction = actions.size();
    actions.addAll(records(written));
    int markAction = actions.size();
    actions.add(openWorkspace(written.workspace()));
    Uni<Receipt> attempt = transact(actions)
        .onFailure(failure -> markDisputed(failure, markAction))
        .retry().withBackOff(CONFLICT_BACKOFF, CONFLICT_MAX_BACKOFF)
        .atMost(CONFLICT_RETRIES);
    return settled(attempt, receiptAction, written,
        canceled -> TransactionActions.refusedAt(canceled, markAction)
            ? BoardError.workspaceDeleted()
            : refusal.apply(canceled));
  }

  private Uni<Receipt> transact(List<TransactWriteItem> actions) {
    TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
        .transactItems(actions).build();
    return Uni.createFrom()
        .completionStage(() -> dynamo.transactWriteItems(request))
        .onItem().<Receipt>transform(done -> null);
  }

  private Uni<Receipt> settled(Uni<Receipt> attempt, int receiptAction,
      Written written,
      Function<TransactionCanceledException, Throwable> refusal) {
    return attempt
        .onFailure(TransactionCanceledException.class)
        .recoverWithUni(failure -> settle(
            (TransactionCanceledException) failure, receiptAction, written,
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

  private List<TransactWriteItem> records(Written written) {
    Instant now = clock.instant();
    List<TransactWriteItem> actions = new ArrayList<>();
    actions.add(BoardTable.put(table,
        ReceiptItem.of(written.workspace(), written.context(),
            written.outcome(), written.image(), now.plus(RECEIPT_LIFETIME)),
        ReceiptItem.absentOrExpired(now)));
    for (DomainFact fact : written.facts()) {
      String eventId = eventIds.get();
      actions.add(BoardTable.put(table, outbox(written, fact, eventId, now),
          null));
      if (fact instanceof CardFact) {
        actions.add(BoardTable.put(table, activity(written, fact, eventId),
            null));
      }
    }
    return actions;
  }

  /**
   * WHY: a transação que encontra outra em curso nos mesmos itens volta com
   * {@code TransactionConflict}, sem a condição conferida; é a mesma disputa
   * da revisão velha, e o caso de uso lê de novo e tenta outra vez.
   */
  private Uni<Receipt> settle(TransactionCanceledException canceled,
      int receiptAction, Written written,
      Function<TransactionCanceledException, Throwable> refusal) {
    if (!TransactionActions.refusedAt(canceled, receiptAction)) {
      return Uni.createFrom().failure(disputedOr(canceled, refusal));
    }
    CommandContext context = written.context();
    return receipts
        .find(written.workspace(), context.actor(), context.idempotencyKey())
        .map(receipt -> sameRequest(receipt, context, canceled));
  }

  private static Throwable disputedOr(TransactionCanceledException canceled,
      Function<TransactionCanceledException, Throwable> refusal) {
    if (TransactionActions.disputed(canceled)) {
      return BoardError.preconditionFailed(DISPUTED);
    }
    return refusal.apply(canceled);
  }

  private static Receipt sameRequest(Receipt receipt, CommandContext context,
      TransactionCanceledException canceled) {
    if (receipt == null) {
      throw canceled;
    }
    if (!receipt.answers(context.requestHash())) {
      throw BoardError.idempotencyKeyReused(KEY_REUSED);
    }
    return receipt;
  }

  /**
   * NOTE: o envelope do ADR 0032, com o autor do fato (a pessoa ou
   * {@code system}), na forma de item da lib {@code outbox}. A causa do
   * comando de uma pessoa é a chave de idempotência; o comando de uma política
   * usa como chave o {@code eventId} do fato que a acionou, que vira a causa
   * do mesmo jeito; a resposta a um pedido de marco leva a causa e a
   * correlação do próprio pedido ({@link #causationOf}).
   */
  private static Map<String, AttributeValue> outbox(Written written,
      DomainFact fact, String eventId, Instant now) {
    Occurrence occurrence = fact.occurrence();
    Causation causation = causationOf(written, fact);
    ChainLink chain = written.context().chain();
    OutboxEvent event = new OutboxEvent(eventId, fact.type(),
        occurrence.workspaceId(), occurrence.aggregateId(),
        written.versionOf(fact).value(), occurrence.actor(),
        causation.correlationId(), causation.causationId(), ORIGIN,
        occurrence.occurredAt(), body(fact), chain.depth(),
        chain.automationId());
    return OutboxItem.of(written.workspace().value(), event, now,
        now.plus(OUTBOX_LIFETIME), MESSAGES,
        ChangeEntries.of(fact, written.boardOf(fact)));
  }

  private static Map<String, AttributeValue> activity(Written written,
      DomainFact fact, String eventId) {
    Occurrence occurrence = fact.occurrence();
    Causation causation = causationOf(written, fact);
    ChainLink chain = written.context().chain();
    CardActivity entry = new CardActivity(eventId, fact.type(),
        occurrence.actor(), Instant.parse(occurrence.occurredAt()),
        causation.correlationId(), Optional.of(causation.causationId()),
        history(fact),
        chain.automationId() == null
            ? Optional.empty()
            : Optional.of(chain));
    return ACTIVITY_SCHEMA.itemToMap(ActivityItem.of(written.workspace(),
        new CardId(occurrence.aggregateId()), entry), true);
  }

  /**
   * A causa e a correlação do fato: as que ele traz, quando sai numa
   * transação aberta por outro pedido, ou as do comando.
   */
  private static Causation causationOf(Written written, DomainFact fact) {
    CommandContext context = written.context();
    return fact.occurrence().causation().orElseGet(
        () -> new Causation(context.causationId(), context.correlationId()));
  }

  /**
   * O corpo do fato no histórico do cartão. WHY: os dados que o evento trouxe
   * são do processo e vão só na mensagem ao {@code run}; o histórico, que o
   * quadro mostra, fica com o Início e a ocorrência.
   */
  static String history(DomainFact fact) {
    if (fact instanceof RunStartRequested requested) {
      return body(requested.withoutEventData());
    }
    return body(fact);
  }

  /** Os campos do fato sem os opcionais vazios, que o esquema não aceita. */
  static String body(DomainFact fact) {
    ObjectNode fields = JSON.valueToTree(fact);
    List<String> absent = new ArrayList<>();
    for (Map.Entry<String, JsonNode> field : fields.properties()) {
      if (field.getValue().isNull()) {
        absent.add(field.getKey());
      }
    }
    fields.remove(absent);
    return fields.toString();
  }

  /**
   * WHY: a ocorrência vai no envelope, e não no corpo; ignorá-la no mapeador
   * também evita serializar o {@code Optional} da causa, que o Jackson sem o
   * módulo jdk8 recusa.
   */
  @JsonIgnoreType
  private abstract static class OutsideTheBody {
  }

  /**
   * WHY: o {@link #body} só tira os nulos do primeiro nível, e o esquema do
   * {@code run.start-requested.v1} não aceita nulo no Início sem gatilho.
   */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  private abstract static class WithoutTheAbsent {
  }

}
