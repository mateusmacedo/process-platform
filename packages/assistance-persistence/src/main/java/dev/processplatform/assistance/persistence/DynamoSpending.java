package dev.processplatform.assistance.persistence;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import dev.processplatform.assistance.core.domain.model.MonthlySpend;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.SpendReservations;
import dev.processplatform.assistance.core.domain.port.out.Spending;
import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.WriteDisputeLines;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;

/**
 * O gasto de cada espaço no DynamoDB, um item por mês. A reserva de cada volta
 * entra no comprometido antes da chamada, na mesma transação do registro dela, e
 * a liquidação troca o teto pelo custo real no mês da reserva.
 */
@ApplicationScoped
public class DynamoSpending implements Spending, SpendReservations {

  /** O que conta contra o teto: o gasto e o reservado em aberto. */
  private static final String COMMITTED = "committed";
  /** Só o custo real das chamadas liquidadas, no item do mês. */
  private static final String SPENT = "spent";
  /** O custo real no registro da chamada. */
  private static final String SETTLED = "settledMicros";
  private static final String RESERVED = "reservedMicros";
  private static final String MONTH = "monthSort";
  private static final String STATE = "state";
  private static final String OPEN = "open";
  private static final String DONE = "settled";

  private final DynamoDbAsyncClient dynamo;
  private final TableName table;
  private final SpendLimit limit;
  private final WriteDisputeLines disputes;

  @Inject
  public DynamoSpending(DynamoDbAsyncClient dynamo, TableName table,
      SpendLimit limit) {
    this(dynamo, table, limit, WriteDisputeLines.ofThisApplication());
  }

  DynamoSpending(DynamoDbAsyncClient dynamo, TableName table,
      SpendLimit limit, WriteDisputeLines disputes) {
    this.dynamo = dynamo;
    this.table = table;
    this.limit = limit;
    this.disputes = disputes;
  }

  @Override
  public Uni<MonthlySpend> of(WorkspaceId workspace, Instant at) {
    GetItemRequest request = GetItemRequest.builder().tableName(table.value())
        .key(AssistanceTable.spendKey(workspace, at)).consistentRead(true)
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            && response.item().containsKey(COMMITTED)
                ? Long.parseLong(response.item().get(COMMITTED).n())
                : 0)
        .map(committed -> new MonthlySpend(committed, limit.micros()));
  }

  // WHY: só a recusa do teto do mês, a primeira escrita, é "sem limite"; a da
  // chamada repetida é falha, e não pode virar aviso de gasto à pessoa.
  @Override
  public Uni<Boolean> reserve(Suggestion attempted, int call,
      long ceilingMicros, Instant at) {
    if (ceilingMicros > limit.micros()) {
      return Uni.createFrom().item(false);
    }
    TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
        .transactItems(
            hold(attempted.workspace(), ceilingMicros, at),
            openCall(attempted, call, ceilingMicros, at))
        .build();
    return disputed(attempted, request).replaceWith(Boolean.TRUE)
        .onFailure(failure -> Transactions.isRefusedAt(failure, 0))
        .recoverWithItem(Boolean.FALSE);
  }

  @Override
  public Uni<Void> settle(Suggestion attempted, int call, long costMicros,
      Instant at) {
    Map<String, AttributeValue> key = AssistanceTable.callKey(
        attempted.workspace(), attempted.id(), attempted.attempts(), call);
    GetItemRequest request = GetItemRequest.builder().tableName(table.value())
        .key(key).consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .flatMap(response -> response.hasItem()
            && OPEN.equals(response.item().get(STATE).s())
                ? close(attempted, key, response.item(), costMicros)
                : Uni.createFrom().voidItem());
  }

  /** WHY: a condição sobre o registro aberto faz a repetição não somar. */
  private Uni<Void> close(Suggestion attempted,
      Map<String, AttributeValue> callKey,
      Map<String, AttributeValue> call, long costMicros) {
    long reserved = Long.parseLong(call.get(RESERVED).n());
    TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
        .transactItems(
            monthCorrected(callKey, call.get(MONTH), costMicros - reserved,
                costMicros),
            callClosed(callKey, costMicros))
        .build();
    return disputed(attempted, request)
        .onFailure(Transactions::isRefused).recoverWithNull();
  }

  private TransactWriteItem monthCorrected(
      Map<String, AttributeValue> callKey, AttributeValue month,
      long difference, long costMicros) {
    return TransactWriteItem.builder()
        .update(update -> update.tableName(table.value())
            .key(Map.of(AssistanceTable.PARTITION,
                callKey.get(AssistanceTable.PARTITION), AssistanceTable.SORT,
                month))
            .updateExpression("ADD #committed :difference, #spent :cost")
            .expressionAttributeNames(
                Map.of("#committed", COMMITTED, "#spent", SPENT))
            .expressionAttributeValues(Map.of(":difference",
                AssistanceTable.number(difference), ":cost",
                AssistanceTable.number(costMicros))))
        .build();
  }

  private TransactWriteItem callClosed(Map<String, AttributeValue> callKey,
      long costMicros) {
    return TransactWriteItem.builder()
        .update(update -> update.tableName(table.value()).key(callKey)
            .updateExpression("SET #state = :done, #settled = :cost")
            .conditionExpression("#state = :open")
            .expressionAttributeNames(
                Map.of("#state", STATE, "#settled", SETTLED))
            .expressionAttributeValues(Map.of(":done",
                AssistanceTable.text(DONE), ":open", AssistanceTable.text(OPEN),
                ":cost", AssistanceTable.number(costMicros))))
        .build();
  }

  /**
   * WHY: as respostas de um mesmo espaço somam no mesmo item, e duas
   * transações juntas nele se cancelam; a que perde tenta de novo.
   */
  private Uni<Void> disputed(Suggestion attempted,
      TransactWriteItemsRequest request) {
    AtomicInteger writes = new AtomicInteger();
    Uni<Void> write = Uni.createFrom()
        .completionStage(() -> dynamo.transactWriteItems(request))
        .onSubscription().invoke(writes::incrementAndGet).replaceWithVoid();
    return Transactions.retryingConflicts(write).onItemOrFailure()
        .invoke((done, failure) -> disputes.ended(idsOf(attempted),
            writes.get(), Transactions.isConflict(failure)));
  }

  private TransactWriteItem hold(WorkspaceId workspace, long ceilingMicros,
      Instant at) {
    return TransactWriteItem.builder()
        .update(update -> update.tableName(table.value())
            .key(AssistanceTable.spendKey(workspace, at))
            .updateExpression(
                "SET #type = :type, #ttl = :ttl ADD #committed :ceiling")
            .conditionExpression(
                "attribute_not_exists(#committed) OR #committed <= :room")
            .expressionAttributeNames(
                Map.of("#committed", COMMITTED, "#type", AssistanceTable.TYPE,
                    "#ttl", AssistanceTable.TTL))
            .expressionAttributeValues(Map.of(":ceiling",
                AssistanceTable.number(ceilingMicros), ":room",
                AssistanceTable.number(limit.micros() - ceilingMicros), ":type",
                AssistanceTable.text("assistance-spend"), ":ttl",
                monthKeptUntil(at))))
        .build();
  }

  private TransactWriteItem openCall(Suggestion attempted, int call,
      long ceilingMicros, Instant at) {
    Map<String, AttributeValue> item = new HashMap<>(AssistanceTable.callKey(
        attempted.workspace(), attempted.id(), attempted.attempts(), call));
    item.put(AssistanceTable.TYPE, AssistanceTable.text("assistance-call"));
    item.put(RESERVED, AssistanceTable.number(ceilingMicros));
    item.put(STATE, AssistanceTable.text(OPEN));
    item.put(MONTH, AssistanceTable.spendKey(attempted.workspace(), at)
        .get(AssistanceTable.SORT));
    item.put(AssistanceTable.TTL, AssistanceTable.number(attempted.expiresAt()
        .plus(AssistanceTable.SUGGESTION_RETENTION).getEpochSecond()));
    return TransactWriteItem.builder()
        .put(put -> put.tableName(table.value()).item(item)
            .conditionExpression("attribute_not_exists(pk)"))
        .build();
  }

  private static AttributeValue monthKeptUntil(Instant at) {
    return AssistanceTable.number(
        at.plus(AssistanceTable.SPEND_RETENTION).getEpochSecond());
  }

  private static Map<String, String> idsOf(Suggestion suggestion) {
    return Map.of(LogContext.WORKSPACE_ID, suggestion.workspace().value(),
        LogContext.SUGGESTION_ID, suggestion.id().value());
  }
}
