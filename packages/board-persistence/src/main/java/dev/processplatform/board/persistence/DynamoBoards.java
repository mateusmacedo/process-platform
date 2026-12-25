package dev.processplatform.board.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteDispute;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.WriteDisputes;
import dev.processplatform.outbox.TransactionActions;
import dev.processplatform.outbox.WriteDisputeLines;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.GetItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.Page;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: toda gravação é uma transação que começa pelo quadro (ação 0), com a
 * reserva do nome nas ações seguintes e, depois delas, o recibo, a outbox e o
 * histórico do {@link CommandRecords}; o motivo do cancelamento diz qual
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
  private static final TableSchema<BoardItem> BOARD_SCHEMA = TableSchema
      .fromBean(BoardItem.class);
  private static final TableSchema<BoardNameItem> NAME_SCHEMA = TableSchema
      .fromBean(BoardNameItem.class);

  private final String table;
  private final DynamoDbAsyncTable<BoardItem> boards;
  private final DynamoDbAsyncTable<ItemKey> keys;
  private final CommandRecords records;
  private final WriteDisputes disputes;

  @Inject
  public DynamoBoards(DynamoDbEnhancedAsyncClient client, TableName tableName,
      CommandRecords records) {
    this(client, tableName, records,
        new LoggedWriteDisputes(WriteDisputeLines.ofThisApplication()));
  }

  DynamoBoards(DynamoDbEnhancedAsyncClient client, TableName tableName,
      CommandRecords records, WriteDisputes disputes) {
    this.table = tableName.value();
    this.boards = client.table(tableName.value(), BOARD_SCHEMA);
    this.keys = client.table(tableName.value(),
        TableSchema.fromBean(ItemKey.class));
    this.records = records;
    this.disputes = disputes;
  }

  @Override
  public void disputeEnded(WriteDispute dispute) {
    disputes.disputeEnded(dispute);
  }

  @Override
  public Uni<Board> find(WorkspaceId workspace, BoardId id) {
    GetItemEnhancedRequest request = GetItemEnhancedRequest.builder()
        .key(boardKey(workspace, id)).consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> boards.getItem(request))
        .onItem().ifNotNull().transform(BoardItem::toBoard);
  }

  @Override
  public Uni<Board> create(Change<Board> creation, CommandContext context) {
    Board board = creation.state();
    Revision stored = board.revision().next();
    Map<String, AttributeValue> image = BOARD_SCHEMA
        .itemToMap(BoardItem.of(board, stored), true);
    List<TransactWriteItem> actions = List.of(
        BoardTable.put(table, image, BoardTable.ABSENT),
        nameReservation(board));
    return records
        .commit(actions,
            written(board, creation, context, stored, Outcome.CREATED, image),
            canceled -> refusal(canceled, NAME_ON_CREATE))
        .map(winner -> winner == null
            ? revised(board, stored)
            : winner.result(Board.class));
  }

  @Override
  public Uni<Board> save(Board read, Change<Board> change,
      CommandContext context) {
    Board changed = change.state();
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
    Map<String, AttributeValue> image = BOARD_SCHEMA
        .itemToMap(BoardItem.of(changed, stored), true);
    return records
        .commit(actions,
            written(changed, change, context, stored, Outcome.CHANGED, image),
            canceled -> refusal(canceled, NAME_ON_RENAME))
        .map(winner -> winner == null
            ? revised(changed, stored)
            : winner.result(Board.class));
  }

  @Override
  public Uni<Void> delete(Change<Board> deletion, CommandContext context) {
    Board board = deletion.state();
    Revision stored = board.revision().next();
    return partitionKeys(board)
        .flatMap(found -> records.commit(deletionOf(board, found),
            written(board, deletion, context, stored, Outcome.DELETED, null),
            canceled -> refusal(canceled, BOARD_ACTION)))
        .replaceWithVoid();
  }

  @Override
  public Uni<Results> list(WorkspaceId workspace, Listing listing) {
    return firstPage(workspace, listing).map(page -> new Results(
        page.items().stream().map(BoardItem::toBoard).toList(),
        BoardsCursor.encode(page.lastEvaluatedKey())));
  }

  private static CommandRecords.Written written(Board board,
      Change<Board> change, CommandContext context, Revision stored,
      Outcome outcome, Map<String, AttributeValue> image) {
    return new CommandRecords.Written(board.workspace(), context,
        change.facts(), stored, outcome, image);
  }

  private TransactWriteItem nameRelease(Board board) {
    return BoardTable.delete(table, nameKeyOf(board), null);
  }

  private TransactWriteItem nameReservation(Board board) {
    return BoardTable.put(table,
        NAME_SCHEMA.itemToMap(BoardNameItem.of(board), true),
        BoardTable.ABSENT);
  }

  // WHY: o quadro vem primeiro, porque revisão velha também explica o nome
  // ocupado (outro pedido pode ter renomeado o quadro enquanto este lia).
  private static Throwable refusal(TransactionCanceledException canceled,
      int nameAction) {
    if (TransactionActions.refusedAt(canceled, BOARD_ACTION)) {
      return BoardError.preconditionFailed(CHANGED);
    }
    if (TransactionActions.refusedAt(canceled, nameAction)) {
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

  // NOTE: a transação tem teto de 100 ações; o quadro, o nome, o que mora na
  // partição (colunas e tipos de cartão), o recibo e o fato cabem nele.
  private List<TransactWriteItem> deletionOf(Board board,
      List<ItemKey> stored) {
    List<TransactWriteItem> actions = new ArrayList<>();
    actions.add(BoardTable.delete(table,
        BoardTable.keyOf(BoardTable.board(board.workspace(), board.id()),
            BoardTable.BOARD_SORT_KEY),
        BoardTable.unchangedAndEmpty(board.revision().value())));
    actions.add(nameRelease(board));
    for (ItemKey item : stored) {
      if (!item.isBoard()) {
        actions.add(BoardTable.delete(table,
            BoardTable.keyOf(item.getPk(), item.getSk()), null));
      }
    }
    return actions;
  }

  private Uni<Page<BoardItem>> firstPage(WorkspaceId workspace,
      Listing listing) {
    return Uni.createFrom().completionStage(() -> {
      QueryEnhancedRequest.Builder request = QueryEnhancedRequest.builder()
          .queryConditional(QueryConditional.keyEqualTo(
              BoardTable.partition(BoardTable.boards(workspace))))
          .limit(listing.limit());
      BoardsCursor.decode(workspace, listing.cursor())
          .ifPresent(request::exclusiveStartKey);
      List<Page<BoardItem>> pages = new ArrayList<>(1);
      return boards.index(BoardTable.BY_NAME_INDEX).query(request.build())
          .limit(1)
          .subscribe(pages::add).thenApply(done -> pages.get(0));
    });
  }

  private static Key boardKey(WorkspaceId workspace, BoardId id) {
    return BoardTable.key(BoardTable.board(workspace, id),
        BoardTable.BOARD_SORT_KEY);
  }

  private static Map<String, AttributeValue> nameKeyOf(Board board) {
    return BoardTable.keyOf(
        BoardTable.boardName(board.workspace(), board.nameKey()),
        BoardTable.NAME);
  }

  private static Board revised(Board board, Revision stored) {
    return new Board(board.id(), board.workspace(), board.name(),
        board.codePrefix(), board.rules(), board.doneColumn(), board.labels(),
        board.nextNumber(), board.cardCount(), stored);
  }
}
