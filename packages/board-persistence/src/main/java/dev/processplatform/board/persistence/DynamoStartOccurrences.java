package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.CardActions.image;
import static dev.processplatform.board.persistence.CardActions.refusedAmong;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BindingOccurrences;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.OccurrenceWait;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.StartOccurrences;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.Page;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/**
 * NOTE: cada desfecho de uma ocorrência passa pelo {@link CommandRecords}, e
 * o recibo da chave dela, na mesma transação, é o que faz a repetição não
 * mudar nada. O recibo da espera e o da recusa não têm resultado, porque não
 * há recurso a devolver.
 *
 * <p>
 * A fila de cada coluna são os itens {@link OccurrenceWaitItem}, lidos pela
 * chave, com leitura forte. A recusada é um contador por vínculo e código,
 * somado no lugar, que o TTL da tabela apaga {@link #REFUSED_LIFETIME} depois
 * da última.
 */
@ApplicationScoped
public class DynamoStartOccurrences implements StartOccurrences {

  static final TableSchema<OccurrenceWaitItem> WAIT_SCHEMA = TableSchema
      .fromBean(OccurrenceWaitItem.class);
  static final Duration REFUSED_LIFETIME = Duration.ofDays(30);
  private static final String CHANGED = "O quadro, a coluna ou a fila das"
      + " ocorrências mudaram desde a leitura.";
  private static final String BINDING_KEY = "bindingKey";
  private static final String CODE = "code";
  private static final String COUNT = "count";
  private static final String LAST_AT = "lastAt";
  private static final String SORT = "sk";

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final DynamoDbAsyncTable<OccurrenceWaitItem> queue;
  private final CardActions actions;
  private final CommandRecords records;

  public DynamoStartOccurrences(DynamoDbAsyncClient dynamo,
      DynamoDbEnhancedAsyncClient client, TableName tableName,
      CommandRecords records) {
    this.dynamo = dynamo;
    this.table = tableName.value();
    this.queue = client.table(tableName.value(), WAIT_SCHEMA);
    this.actions = new CardActions(tableName.value());
    this.records = records;
  }

  /** Grava o cartão como o {@link DynamoCards#create}, e mexe na fila junto. */
  @Override
  public Uni<Boolean> create(Cards.NewCard creation,
      Optional<OccurrenceWait> left, CommandContext context) {
    WorkspaceId workspace = creation.board().workspace();
    Card card = creation.card().state();
    Revision stored = card.revision().next();
    Map<String, AttributeValue> image = image(workspace, card, stored);
    List<TransactWriteItem> writes = new ArrayList<>(List.of(
        actions.fresh(image),
        actions.numbering(creation.board(), card.number(), 1),
        actions.columnOverRevision(workspace, creation.column())));
    left.ifPresent(wait -> writes.add(leaving(workspace, wait)));
    int count = writes.size();
    return records
        .commitWhileOpen(writes,
            new CommandRecords.Written(workspace, context,
                creation.card().facts(), stored, Outcome.CREATED, image)
                .on(card.board()),
            canceled -> refusedAmong(canceled, count, CHANGED))
        .map(Objects::isNull);
  }

  @Override
  public Uni<Boolean> hold(WorkspaceId workspace, OccurrenceWait wait,
      Column full, CommandContext context) {
    TransactWriteItem queued = BoardTable.put(table,
        WAIT_SCHEMA.itemToMap(OccurrenceWaitItem.of(workspace, wait), true),
        BoardTable.ABSENT);
    return first(List.of(queued, actions.columnUnchanged(workspace, full)),
        withoutResult(workspace, context));
  }

  @Override
  public Uni<Boolean> refuse(WorkspaceId workspace, Refused refused,
      CommandContext context) {
    List<TransactWriteItem> writes = new ArrayList<>();
    writes.add(counted(workspace, refused));
    refused.left().ifPresent(wait -> writes.add(leaving(workspace, wait)));
    return first(writes, withoutResult(workspace, context));
  }

  private static CommandRecords.Written withoutResult(WorkspaceId workspace,
      CommandContext context) {
    return new CommandRecords.Written(workspace, context, List.of(),
        Revision.unsaved(), Outcome.EXECUTED, null);
  }

  /** Verdadeiro quando esta gravação foi a que deu o desfecho. */
  private Uni<Boolean> first(List<TransactWriteItem> writes,
      CommandRecords.Written written) {
    int count = writes.size();
    return records
        .commit(writes, written,
            canceled -> refusedAmong(canceled, count, CHANGED))
        .map(Objects::isNull);
  }

  private TransactWriteItem leaving(WorkspaceId workspace,
      OccurrenceWait wait) {
    return BoardTable.delete(table, keyOf(workspace, wait),
        BoardTable.PRESENT);
  }

  private static Map<String, AttributeValue> keyOf(WorkspaceId workspace,
      OccurrenceWait wait) {
    return BoardTable.keyOf(
        BoardTable.occurrences(workspace, wait.request().board()),
        BoardTable.waiting(wait));
  }

  private TransactWriteItem counted(WorkspaceId workspace, Refused refused) {
    String code = refused.reason().code();
    Instant expiresAt = refused.at().plus(REFUSED_LIFETIME);
    return TransactWriteItem.builder().update(update -> update
        .tableName(table)
        .key(BoardTable.keyOf(
            BoardTable.occurrences(workspace, refused.board()),
            BoardTable.refused(refused.key(), code)))
        .updateExpression("SET #bindingKey = :bindingKey, #code = :code,"
            + " #lastAt = :lastAt, #expiresAt = :expiresAt ADD #count :one")
        .expressionAttributeNames(Map.of("#bindingKey", BINDING_KEY,
            "#code", CODE, "#lastAt", LAST_AT, "#expiresAt", "expiresAt",
            "#count", COUNT))
        .expressionAttributeValues(Map.of(":bindingKey",
            AttributeValue.fromS(refused.key().value()), ":code",
            AttributeValue.fromS(code), ":lastAt",
            AttributeValue.fromS(refused.at().toString()), ":expiresAt",
            AttributeValue.fromN(Long.toString(expiresAt.getEpochSecond())),
            ":one", AttributeValue.fromN("1"))))
        .build();
  }

  @Override
  public Uni<OccurrenceWait> oldest(WorkspaceId workspace, BoardId board,
      ColumnId column) {
    QueryEnhancedRequest request = QueryEnhancedRequest.builder()
        .queryConditional(QueryConditional.sortBeginsWith(BoardTable.key(
            BoardTable.occurrences(workspace, board),
            BoardTable.waitsIn(column))))
        .consistentRead(true).limit(1).build();
    return Uni.createFrom().completionStage(() -> {
      List<Page<OccurrenceWaitItem>> pages = new ArrayList<>(1);
      return queue.query(request).limit(1).subscribe(pages::add)
          .thenApply(done -> pages.get(0));
    }).map(page -> page.items().isEmpty()
        ? null
        : page.items().get(0).toWait());
  }

  @Override
  public Uni<List<Queued>> all() {
    return scanned(null, List.of());
  }

  private Uni<List<Queued>> scanned(Map<String, AttributeValue> start,
      List<Queued> found) {
    return Uni.createFrom()
        .completionStage(() -> dynamo.scan(page(start)))
        .flatMap(page -> {
          List<Queued> collected = withPage(found, page);
          boolean more = page.hasLastEvaluatedKey()
              && !page.lastEvaluatedKey().isEmpty();
          if (!more) {
            return Uni.createFrom().item(collected);
          }
          return scanned(page.lastEvaluatedKey(), collected);
        });
  }

  private ScanRequest page(Map<String, AttributeValue> start) {
    ScanRequest.Builder request = ScanRequest.builder().tableName(table)
        .indexName(BoardTable.BY_NAME_INDEX)
        .filterExpression("begins_with(#arrival, :occurrence)")
        .expressionAttributeNames(Map.of("#arrival", "gsi2sk"))
        .expressionAttributeValues(Map.of(":occurrence",
            AttributeValue.fromS(BoardTable.OCCURRENCE_PREFIX)));
    if (start != null) {
      request.exclusiveStartKey(start);
    }
    return request.build();
  }

  private static List<Queued> withPage(List<Queued> found,
      ScanResponse page) {
    List<Queued> collected = new ArrayList<>(found);
    for (Map<String, AttributeValue> stored : page.items()) {
      OccurrenceWaitItem item = WAIT_SCHEMA.mapToItem(stored);
      collected.add(new Queued(item.toWorkspace(), item.toWait()));
    }
    return collected;
  }

  @Override
  public Uni<Void> drop(WorkspaceId workspace, OccurrenceWait wait) {
    DeleteItemRequest request = DeleteItemRequest.builder().tableName(table)
        .key(keyOf(workspace, wait)).build();
    return Uni.createFrom().completionStage(() -> dynamo.deleteItem(request))
        .replaceWithVoid();
  }

  /**
   * SAFETY: a leitura pede só o que conta, e nunca o pedido que espera, que
   * leva os dados do evento.
   */
  @Override
  public Uni<Map<BindingKey, BindingOccurrences>> of(WorkspaceId workspace,
      BoardId board) {
    QueryRequest request = QueryRequest.builder().tableName(table)
        .keyConditionExpression("pk = :pk")
        .projectionExpression("#sk, #bindingKey, #code, #count, #lastAt")
        .expressionAttributeNames(Map.of("#sk", SORT, "#bindingKey",
            BINDING_KEY, "#code", CODE, "#count", COUNT, "#lastAt", LAST_AT))
        .expressionAttributeValues(Map.of(":pk",
            AttributeValue.fromS(BoardTable.occurrences(workspace, board))))
        .consistentRead(true).build();
    return shown(request, new Shown());
  }

  private Uni<Map<BindingKey, BindingOccurrences>> shown(
      QueryRequest request, Shown shown) {
    return Uni.createFrom().completionStage(() -> dynamo.query(request))
        .flatMap(page -> {
          shown.add(page);
          boolean more = page.hasLastEvaluatedKey()
              && !page.lastEvaluatedKey().isEmpty();
          if (!more) {
            return Uni.createFrom().item(shown.byBinding());
          }
          return shown(request.toBuilder()
              .exclusiveStartKey(page.lastEvaluatedKey()).build(), shown);
        });
  }

  /** As esperas e as recusas lidas até aqui, por vínculo. */
  private static final class Shown {

    private final Map<BindingKey, Integer> waiting = new HashMap<>();
    private final Map<BindingKey, List<BindingOccurrences.Refused>> refused = new HashMap<>();

    void add(QueryResponse page) {
      for (Map<String, AttributeValue> item : page.items()) {
        BindingKey key = new BindingKey(item.get(BINDING_KEY).s());
        if (item.get(SORT).s().startsWith(BoardTable.WAIT_PREFIX)) {
          waiting.merge(key, 1, Integer::sum);
        } else {
          refused.computeIfAbsent(key, absent -> new ArrayList<>())
              .add(refusedOf(item));
        }
      }
    }

    private static BindingOccurrences.Refused refusedOf(
        Map<String, AttributeValue> item) {
      return new BindingOccurrences.Refused(item.get(CODE).s(),
          Integer.parseInt(item.get(COUNT).n()),
          Instant.parse(item.get(LAST_AT).s()));
    }

    Map<BindingKey, BindingOccurrences> byBinding() {
      Set<BindingKey> keys = new HashSet<>(waiting.keySet());
      keys.addAll(refused.keySet());
      Map<BindingKey, BindingOccurrences> all = new HashMap<>();
      for (BindingKey key : keys) {
        all.put(key, new BindingOccurrences(waiting.getOrDefault(key, 0),
            refused.getOrDefault(key, List.of())));
      }
      return all;
    }
  }
}
