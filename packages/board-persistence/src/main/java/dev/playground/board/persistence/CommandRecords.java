package dev.playground.board.persistence;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.CardActivity;
import dev.playground.board.core.domain.model.CardFact;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.DomainFact;
import dev.playground.board.core.domain.model.Occurrence;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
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
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: o ponto único que completa a transação de um comando (ADR 0032 e ADR
 * 0037). Depois dos itens do agregado vêm o recibo da chave de idempotência,
 * com a condição de ainda não existir, um evento de outbox por fato e, para o
 * fato de cartão, um item de histórico com o mesmo {@code eventId}, a mesma
 * correlação e a mesma causa. Quando a condição do recibo é a que falha,
 * outro pedido com a mesma chave gravou
 * antes: o mesmo pedido recebe o recibo dele, e um pedido diferente,
 * {@code idempotency_key_reused}.
 */
@ApplicationScoped
public class CommandRecords {

  static final Duration RECEIPT_LIFETIME = Duration.ofHours(24);
  static final Duration OUTBOX_LIFETIME = Duration.ofDays(7);
  static final String ORIGIN = "board";
  private static final String KEY_REUSED = "A chave de idempotência já foi"
      + " usada em outro pedido.";
  private static final String DISPUTED = "Outro pedido mudava os mesmos dados"
      + " ao mesmo tempo. Recarregue e tente de novo.";
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final TableSchema<ActivityItem> ACTIVITY_SCHEMA = TableSchema
      .fromBean(ActivityItem.class);

  /**
   * O que o comando gravou: os fatos, a revisão nova do agregado e, para o
   * recibo, o desfecho e a imagem do item ({@code null} quando ele foi
   * apagado). {@code versions} traz a revisão nova de outro agregado da
   * mesma transação que também tem fatos, pelo id dele.
   */
  record Written(WorkspaceId workspace, CommandContext context,
      List<DomainFact> facts, Revision version, Outcome outcome,
      Map<String, AttributeValue> image, Map<String, Revision> versions) {

    Written {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(context, "context");
      Objects.requireNonNull(version, "version");
      Objects.requireNonNull(outcome, "outcome");
      facts = List.copyOf(facts);
      versions = Map.copyOf(versions);
    }

    Written(WorkspaceId workspace, CommandContext context,
        List<DomainFact> facts, Revision version, Outcome outcome,
        Map<String, AttributeValue> image) {
      this(workspace, context, facts, version, outcome, image, Map.of());
    }

    Revision versionOf(DomainFact fact) {
      return versions.getOrDefault(fact.occurrence().aggregateId(), version);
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
    TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
        .transactItems(actions).build();
    return Uni.createFrom()
        .completionStage(() -> dynamo.transactWriteItems(request))
        .onItem().transform(done -> (Receipt) null)
        .onFailure(TransactionCanceledException.class)
        .recoverWithUni(failure -> settle(
            (TransactionCanceledException) failure, receiptAction, written,
            refusal));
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
    if (!BoardTable.refusedAt(canceled, receiptAction)) {
      return Uni.createFrom().failure(disputedOr(canceled, refusal));
    }
    CommandContext context = written.context();
    return receipts
        .find(written.workspace(), context.actor(), context.idempotencyKey())
        .map(receipt -> sameRequest(receipt, context, canceled));
  }

  private static Throwable disputedOr(TransactionCanceledException canceled,
      Function<TransactionCanceledException, Throwable> refusal) {
    if (BoardTable.disputed(canceled)) {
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
   * {@code system}). A causa do comando de uma pessoa é a chave
   * de idempotência; o comando de uma política usa como chave o
   * {@code eventId} do fato que a acionou, que vira a causa do mesmo jeito.
   */
  private static Map<String, AttributeValue> outbox(Written written,
      DomainFact fact, String eventId, Instant now) {
    Occurrence occurrence = fact.occurrence();
    CommandContext context = written.context();
    Map<String, AttributeValue> item = new HashMap<>(BoardTable.keyOf(
        BoardTable.outbox(written.workspace(), eventId), BoardTable.EVENT));
    item.put("eventId", text(eventId));
    item.put("type", text(fact.type()));
    item.put("workspaceId", text(occurrence.workspaceId()));
    item.put("aggregateId", text(occurrence.aggregateId()));
    item.put("aggregateVersion",
        AttributeValue.fromN(Long.toString(written.versionOf(fact).value())));
    item.put("actor", text(occurrence.actor()));
    item.put("correlationId", text(context.correlationId()));
    item.put("causationId", text(context.idempotencyKey().value()));
    item.put("origin", text(ORIGIN));
    item.put("occurredAt", text(occurrence.occurredAt()));
    item.put("body", text(body(fact)));
    item.put(ReceiptItem.EXPIRES_AT,
        ReceiptItem.epochSeconds(now.plus(OUTBOX_LIFETIME)));
    return item;
  }

  private static Map<String, AttributeValue> activity(Written written,
      DomainFact fact, String eventId) {
    Occurrence occurrence = fact.occurrence();
    CommandContext context = written.context();
    CardActivity entry = new CardActivity(eventId, fact.type(),
        occurrence.actor(), Instant.parse(occurrence.occurredAt()),
        context.correlationId(),
        Optional.of(context.idempotencyKey().value()), body(fact));
    return ACTIVITY_SCHEMA.itemToMap(ActivityItem.of(written.workspace(),
        new CardId(occurrence.aggregateId()), entry), true);
  }

  /** Os campos do fato sem a ocorrência, que o envelope já leva. */
  static String body(DomainFact fact) {
    ObjectNode fields = JSON.valueToTree(fact);
    fields.remove("occurrence");
    return fields.toString();
  }

  private static AttributeValue text(String value) {
    return AttributeValue.fromS(value);
  }
}
