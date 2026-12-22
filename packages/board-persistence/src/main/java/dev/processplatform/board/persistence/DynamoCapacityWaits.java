package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.CardActions.image;
import static dev.processplatform.board.persistence.CardActions.refusedAmong;
import static dev.processplatform.board.persistence.CardActions.revised;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CapacityWait;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardMove;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.CapacityWaits;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.Page;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/**
 * NOTE: a fila de cada coluna são os itens {@link WaitItem} da partição do
 * quadro, lidos pela chave, com leitura forte; a lista do reconciliador lê o
 * índice {@code gsi2} inteiro com {@code Scan}, filtrando as esperas, porque a
 * chave dele é por workspace (ADR 0033) e o resto do índice são os quadros. As
 * gravações passam pelo {@link CommandRecords}, como as do
 * {@link DynamoCards}, com o item da fila na mesma transação.
 */
@ApplicationScoped
public class DynamoCapacityWaits implements CapacityWaits {

  static final TableSchema<WaitItem> WAIT_SCHEMA = TableSchema
      .fromBean(WaitItem.class);
  private static final String CHANGED = "O cartão, a coluna ou a fila de"
      + " espera mudaram desde a leitura.";

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final DynamoDbAsyncTable<WaitItem> queue;
  private final CardActions actions;
  private final CommandRecords records;

  public DynamoCapacityWaits(DynamoDbAsyncClient dynamo,
      DynamoDbEnhancedAsyncClient client, TableName tableName,
      CommandRecords records) {
    this.dynamo = dynamo;
    this.table = tableName.value();
    this.queue = client.table(tableName.value(), WAIT_SCHEMA);
    this.actions = new CardActions(tableName.value());
    this.records = records;
  }

  @Override
  public Uni<CapacityWait> oldest(WorkspaceId workspace, BoardId board,
      ColumnId column) {
    QueryEnhancedRequest request = QueryEnhancedRequest.builder()
        .queryConditional(QueryConditional.sortBeginsWith(BoardTable.key(
            BoardTable.board(workspace, board), BoardTable.waitsIn(column))))
        .consistentRead(true).limit(1).build();
    return Uni.createFrom().completionStage(() -> {
      List<Page<WaitItem>> pages = new ArrayList<>(1);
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
        .filterExpression("begins_with(#arrival, :wait)")
        .expressionAttributeNames(Map.of("#arrival", "gsi2sk"))
        .expressionAttributeValues(
            Map.of(":wait", AttributeValue.fromS(BoardTable.WAIT_PREFIX)));
    if (start != null) {
      request.exclusiveStartKey(start);
    }
    return request.build();
  }

  private static List<Queued> withPage(List<Queued> found,
      ScanResponse page) {
    List<Queued> collected = new ArrayList<>(found);
    for (Map<String, AttributeValue> stored : page.items()) {
      WaitItem item = WAIT_SCHEMA.mapToItem(stored);
      collected.add(
          new Queued(item.toWorkspace(), item.toBoard(), item.toWait()));
    }
    return collected;
  }

  /** Grava o cartão inteiro, sobre a revisão lida, e mexe na fila junto. */
  @Override
  public Uni<Card> save(WorkspaceId workspace, Change<Card> change,
      Optional<CapacityWait> left, Optional<Column> guard,
      CommandContext context) {
    Card card = change.state();
    Revision stored = card.revision().next();
    Map<String, AttributeValue> image = image(workspace, card, stored);
    List<TransactWriteItem> writes = new ArrayList<>();
    writes.add(actions.over(image, card));
    guard.ifPresent(
        column -> writes.add(actions.columnUnchanged(workspace, column)));
    writes.addAll(queueChanges(workspace, card.board(), left,
        card.capacityWait()));
    return committed(workspace, change.facts(), card, stored, image, writes,
        context);
  }

  /**
   * Grava o movimento como o {@link DynamoCards#move}, e mexe na fila junto.
   */
  @Override
  public Uni<Card> move(WorkspaceId workspace, CardMove move,
      Optional<CapacityWait> left, CommandContext context) {
    Card card = move.card().state();
    Revision stored = card.revision().next();
    Map<String, AttributeValue> image = image(workspace, card, stored);
    List<TransactWriteItem> writes = new ArrayList<>(
        actions.moved(workspace, move, image));
    writes.addAll(queueChanges(workspace, card.board(), left,
        card.capacityWait()));
    return committed(workspace, move.card().facts(), card, stored, image,
        writes, context);
  }

  @Override
  public Uni<Void> drop(WorkspaceId workspace, BoardId board,
      CapacityWait wait) {
    DeleteItemRequest request = DeleteItemRequest.builder().tableName(table)
        .key(BoardTable.keyOf(BoardTable.board(workspace, board),
            BoardTable.wait(wait.column(), wait.since(), wait.card())))
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.deleteItem(request))
        .replaceWithVoid();
  }

  private Uni<Card> committed(WorkspaceId workspace,
      List<DomainFact> facts,
      Card card, Revision stored, Map<String, AttributeValue> image,
      List<TransactWriteItem> writes, CommandContext context) {
    int written = writes.size();
    return records
        .commit(writes,
            new CommandRecords.Written(workspace, context, facts, stored,
                Outcome.CHANGED, image).on(card.board()),
            canceled -> refusedAmong(canceled, written, CHANGED))
        .map(winner -> winner == null
            ? revised(card, stored)
            : winner.result(Card.class));
  }

  /**
   * Tira da fila a espera lida que estava nela, com a condição de ainda
   * estar, e põe a espera gravada que está na fila, com a condição de ainda
   * não estar. A mesma entrada nos dois é regravada no lugar, com a condição
   * de ainda estar, porque a transação não aceita duas ações no mesmo item; a
   * mesma espera nos dois não muda nada.
   */
  private List<TransactWriteItem> queueChanges(WorkspaceId workspace,
      BoardId board, Optional<CapacityWait> left,
      Optional<CapacityWait> written) {
    Optional<CapacityWait> leaving = left.filter(CapacityWait::isWaiting);
    Optional<CapacityWait> entering = written
        .filter(CapacityWait::isWaiting);
    List<TransactWriteItem> changes = new ArrayList<>();
    if (leaving.equals(entering)) {
      return changes;
    }
    boolean sameEntry = leaving.isPresent() && entering.isPresent()
        && leaving.get().isSameEntry(entering.get());
    if (sameEntry) {
      changes.add(queued(workspace, board, entering.get(),
          BoardTable.PRESENT));
      return changes;
    }
    leaving.ifPresent(wait -> changes.add(BoardTable.delete(table,
        BoardTable.keyOf(BoardTable.board(workspace, board),
            BoardTable.wait(wait.column(), wait.since(), wait.card())),
        BoardTable.PRESENT)));
    entering.ifPresent(wait -> changes
        .add(queued(workspace, board, wait, BoardTable.ABSENT)));
    return changes;
  }

  private TransactWriteItem queued(WorkspaceId workspace, BoardId board,
      CapacityWait wait, Expression condition) {
    return BoardTable.put(table,
        WAIT_SCHEMA.itemToMap(WaitItem.of(workspace, board, wait), true),
        condition);
  }
}
