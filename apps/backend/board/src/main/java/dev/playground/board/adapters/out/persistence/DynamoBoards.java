package dev.playground.board.adapters.out.persistence;

import dev.playground.board.config.BoardConfig;
import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Boards;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.ArrayList;
import java.util.List;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.GetItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.Page;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactDeleteItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactPutItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactWriteItemsEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.Delete;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: toda gravação é uma transação que começa pelo quadro (ação 0), com a
 * reserva do nome nas ações seguintes; o motivo do cancelamento diz qual
 * condição falhou. A leitura do quadro é forte; a lista sai do índice
 * {@code gsi2}, que o DynamoDB atualiza logo depois da escrita: um quadro
 * recém-criado ou renomeado pode levar um instante para aparecer nela.
 */
@ApplicationScoped
public class DynamoBoards implements Boards {

  private static final int BOARD_ACTION = 0;
  private static final int NAME_ON_CREATE = 1;
  private static final int NAME_ON_RENAME = 2;
  private static final String NAME_TAKEN = "Já existe um quadro com este nome"
      + " no espaço de trabalho.";
  private static final String CHANGED = "O quadro mudou desde a última"
      + " leitura. Recarregue e tente de novo.";

  private static final TableSchema<BoardNameItem> NAME_SCHEMA = TableSchema
      .fromBean(BoardNameItem.class);

  private final DynamoDbEnhancedAsyncClient client;
  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final DynamoDbAsyncTable<BoardItem> boards;
  private final DynamoDbAsyncTable<BoardNameItem> names;
  private final DynamoDbAsyncTable<ItemKey> keys;

  DynamoBoards(DynamoDbEnhancedAsyncClient client, DynamoDbAsyncClient dynamo,
      BoardConfig config) {
    this.client = client;
    this.dynamo = dynamo;
    this.table = config.tableName();
    this.boards = client.table(config.tableName(),
        TableSchema.fromBean(BoardItem.class));
    this.names = client.table(config.tableName(), NAME_SCHEMA);
    this.keys = client.table(config.tableName(),
        TableSchema.fromBean(ItemKey.class));
  }

  @Override
  public Uni<Board> find(WorkspaceId workspace, BoardId id) {
    GetItemEnhancedRequest request = GetItemEnhancedRequest.builder()
        .key(boardKey(workspace, id)).consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> boards.getItem(request))
        .onItem().ifNotNull().transform(BoardItem::toBoard);
  }

  @Override
  public Uni<Board> create(Board board) {
    Revision stored = board.revision().next();
    TransactWriteItemsEnhancedRequest request = TransactWriteItemsEnhancedRequest
        .builder()
        .addPutItem(boards, ifAbsent(BoardItem.class,
            BoardItem.of(board, stored)))
        .addPutItem(names, ifAbsent(BoardNameItem.class,
            BoardNameItem.of(board)))
        .build();
    return write(request, NAME_ON_CREATE).replaceWith(revised(board, stored));
  }

  @Override
  public Uni<Board> save(Board read, Board changed) {
    Revision stored = read.revision().next();
    List<TransactWriteItem> actions = new ArrayList<>();
    actions.add(TransactWriteItem.builder()
        .update(BoardConfigurationUpdate.of(table, read, changed, stored))
        .build());
    boolean renamed = !read.nameKey().equals(changed.nameKey());
    if (renamed) {
      actions.add(nameRelease(read));
      actions.add(nameReservation(changed));
    }
    TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
        .transactItems(actions).build();
    return refusingConflicts(Uni.createFrom()
        .completionStage(() -> dynamo.transactWriteItems(request)),
        NAME_ON_RENAME).replaceWith(revised(changed, stored));
  }

  @Override
  public Uni<Void> delete(Board board) {
    return partitionKeys(board)
        .flatMap(stored -> write(deletion(board, stored), BOARD_ACTION));
  }

  @Override
  public Uni<Results> list(WorkspaceId workspace, Listing listing) {
    return firstPage(workspace, listing).map(page -> new Results(
        page.items().stream().map(BoardItem::toBoard).toList(),
        BoardsCursor.encode(page.lastEvaluatedKey())));
  }

  private Uni<Void> write(TransactWriteItemsEnhancedRequest request,
      int nameAction) {
    return refusingConflicts(Uni.createFrom()
        .completionStage(() -> client.transactWriteItems(request)),
        nameAction).replaceWithVoid();
  }

  private static <T> Uni<T> refusingConflicts(Uni<T> write, int nameAction) {
    return write.onFailure(TransactionCanceledException.class)
        .transform(canceled -> refusal(
            (TransactionCanceledException) canceled, nameAction));
  }

  private TransactWriteItem nameRelease(Board board) {
    return TransactWriteItem.builder().delete(Delete.builder()
        .tableName(table)
        .key(NAME_SCHEMA.itemToMap(BoardNameItem.of(board), true)).build())
        .build();
  }

  private TransactWriteItem nameReservation(Board board) {
    return TransactWriteItem.builder().put(Put.builder().tableName(table)
        .item(NAME_SCHEMA.itemToMap(BoardNameItem.of(board), true))
        .conditionExpression(BoardTable.ABSENT.expression()).build())
        .build();
  }

  // WHY: o quadro vem primeiro, porque revisão velha também explica o nome
  // ocupado (outro pedido pode ter renomeado o quadro enquanto este lia).
  private static Throwable refusal(TransactionCanceledException canceled,
      int nameAction) {
    if (BoardTable.refusedAt(canceled, BOARD_ACTION)) {
      return BoardError.preconditionFailed(CHANGED);
    }
    if (BoardTable.refusedAt(canceled, nameAction)) {
      return BoardError.conflict(NAME_TAKEN);
    }
    return canceled;
  }

  private Uni<List<ItemKey>> partitionKeys(Board board) {
    QueryEnhancedRequest request = QueryEnhancedRequest.builder()
        .queryConditional(QueryConditional.keyEqualTo(BoardTable
            .partition(BoardTable.board(board.workspace(), board.id()))))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> {
      List<ItemKey> found = new ArrayList<>();
      return keys.query(request).items().subscribe(found::add)
          .thenApply(done -> found);
    });
  }

  // NOTE: a transação tem teto de 100 ações; o quadro, o nome e o que mora na
  // partição (colunas e tipos de cartão) cabem nele.
  private TransactWriteItemsEnhancedRequest deletion(Board board,
      List<ItemKey> stored) {
    TransactWriteItemsEnhancedRequest.Builder request = TransactWriteItemsEnhancedRequest
        .builder()
        .addDeleteItem(boards, TransactDeleteItemEnhancedRequest.builder()
            .key(boardKey(board.workspace(), board.id()))
            .conditionExpression(
                BoardTable.unchangedAndEmpty(board.revision().value()))
            .build())
        .addDeleteItem(names, nameKey(board));
    for (ItemKey item : stored) {
      if (!item.isBoard()) {
        request.addDeleteItem(keys, item.toKey());
      }
    }
    return request.build();
  }

  private Uni<Page<BoardItem>> firstPage(WorkspaceId workspace,
      Listing listing) {
    return Uni.createFrom().completionStage(() -> {
      QueryEnhancedRequest request = QueryEnhancedRequest.builder()
          .queryConditional(QueryConditional.keyEqualTo(
              BoardTable.partition(BoardTable.boards(workspace))))
          .limit(listing.limit())
          .exclusiveStartKey(
              BoardsCursor.decode(workspace, listing.cursor()))
          .build();
      List<Page<BoardItem>> pages = new ArrayList<>(1);
      return boards.index(BoardTable.BY_NAME_INDEX).query(request).limit(1)
          .subscribe(pages::add).thenApply(done -> pages.get(0));
    });
  }

  private static <T> TransactPutItemEnhancedRequest<T> ifAbsent(Class<T> type,
      T item) {
    return TransactPutItemEnhancedRequest.builder(type).item(item)
        .conditionExpression(BoardTable.ABSENT).build();
  }

  private static Key boardKey(WorkspaceId workspace, BoardId id) {
    return BoardTable.key(BoardTable.board(workspace, id), BoardTable.BOARD);
  }

  private static Key nameKey(Board board) {
    return BoardTable.key(
        BoardTable.boardName(board.workspace(), board.nameKey()),
        BoardTable.NAME);
  }

  private static Board revised(Board board, Revision stored) {
    return new Board(board.id(), board.workspace(), board.name(),
        board.codePrefix(), board.rules(), board.doneColumn(),
        board.nextNumber(), board.cardCount(), stored);
  }
}
