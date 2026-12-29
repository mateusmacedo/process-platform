package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.board.persistence.MockedDynamo.CONTEXT;
import static dev.processplatform.board.persistence.MockedDynamo.NONE;
import static dev.processplatform.board.persistence.MockedDynamo.assertFails;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static dev.processplatform.board.persistence.MockedDynamo.canceled;
import static dev.processplatform.board.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardFact;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRule;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.Label;
import dev.processplatform.board.core.domain.model.LabelId;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

class DynamoBoardsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId ID = new BoardId("b-1");
  private static final Revision SAVED = new Revision(3);
  private static final String PARTITION = "WS#w-1#BOARD#b-1";

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoBoards boards = new DynamoBoards(dynamo.enhanced,
      MockedDynamo.CONFIG, dynamo.records());
  private static final Authorship BY = MockedDynamo.by(WORKSPACE);

  private static final TableSchema<BoardItem> BOARD_ITEMS = TableSchema
      .fromBean(BoardItem.class);

  private static Board purchases() {
    return new Board(ID, WORKSPACE, "Compras", CodePrefix.standard(),
        new BoardRules(Set.of(BoardRule.DONE_WAITS_BLOCKERS)),
        Optional.of(new ColumnId("c-done")), BoardLabels.none(), 13, 12, SAVED);
  }

  /**
   * NOTE: a exclusão de verdade recusa quadro com cartões; o adaptador só
   * grava o estado e o fato que recebe.
   */
  private static Change<Board> deletion() {
    return Change.of(purchases(),
        new BoardFact.BoardDeleted(BY.occurrence(ID.value())));
  }

  private static Map<String, AttributeValue> stored(Board board) {
    return row(BoardItem.class, BoardItem.of(board, board.revision()));
  }

  private static Map<String, AttributeValue> keyRow(String pk, String sk) {
    return Map.of("pk", AttributeValue.fromS(pk), "sk",
        AttributeValue.fromS(sk));
  }

  private static String encoded(String text) {
    return Base64.getUrlEncoder().withoutPadding()
        .encodeToString(text.getBytes(StandardCharsets.UTF_8));
  }

  private static BoardError refusal(Uni<?> write) {
    return assertThrows(BoardError.class, () -> await(write));
  }

  private TransactWriteItem action(int index) {
    TransactWriteItemsRequest sent = dynamo.transaction();
    return sent.transactItems().get(index);
  }

  @Test
  void findsTheBoardWithAStrongRead() {
    dynamo.reads(stored(purchases()));

    assertEquals(purchases(), await(boards.find(WORKSPACE, ID)));
    assertTrue(dynamo.get().consistentRead());
    assertEquals(PARTITION, dynamo.get().key().get("pk").s());
    assertEquals("BOARD", dynamo.get().key().get("sk").s());
  }

  @Test
  void answersNullForABoardThatIsNotStored() {
    dynamo.reads(null);

    assertNull(await(boards.find(WORKSPACE, ID)));
  }

  @Test
  void createsTheBoardAndReservesItsNameInOneTransaction() {
    dynamo.acceptsWrites();
    Change<Board> fresh = Board.create(ID, " Cômpras ",
        CodePrefix.standard(), BY);

    Board created = await(boards.create(fresh, CONTEXT));

    assertEquals(new Revision(1), created.revision());
    TransactWriteItemsRequest sent = dynamo.transaction();
    assertEquals(4, sent.transactItems().size());
    Map<String, AttributeValue> board = action(0).put().item();
    assertEquals(PARTITION, board.get("pk").s());
    assertEquals("WS#w-1#BOARDS", board.get("gsi2pk").s());
    assertEquals("NAME#compras#b-1", board.get("gsi2sk").s());
    assertEquals("1", board.get("revision").n());
    assertEquals("0", board.get("cardCount").n());
    assertEquals("attribute_not_exists(pk)",
        action(0).put().conditionExpression());
    assertEquals("WS#w-1#BOARDNAME#compras",
        action(1).put().item().get("pk").s());
    assertEquals("attribute_not_exists(pk)",
        action(1).put().conditionExpression());
  }

  @Test
  void refusesACreationWhenTheNameIsTaken() {
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED));

    BoardError error = refusal(boards.create(
        Board.create(ID, "Compras", CodePrefix.standard(), BY), CONTEXT));

    assertEquals(Code.CONFLICT, error.code());
  }

  @Test
  void renamesOverTheRevisionReadWithoutTouchingTheCounters() {
    dynamo.acceptsWrites();
    Board read = purchases();

    Board saved = await(
        boards.save(read, read.rename("Vendas", BY), CONTEXT));

    assertEquals(SAVED.next(), saved.revision());
    assertEquals(5, dynamo.transaction().transactItems().size());
    String update = action(0).update().updateExpression();
    assertTrue(update.startsWith("SET #name = :name"), update);
    assertTrue(update.contains("#doneColumnId = :doneColumnId"), update);
    assertFalse(update.contains("cardCount"), update);
    assertFalse(update.contains("nextNumber"), update);
    assertFalse(update.contains("REMOVE #doneColumnId"), update);
    assertTrue(update.endsWith(" REMOVE #labels"), update);
    assertEquals("NAME#vendas#b-1", action(0).update()
        .expressionAttributeValues().get(":gsi2sk").s());
    assertEquals("#revision = :expected",
        action(0).update().conditionExpression());
    assertEquals("3", action(0).update().expressionAttributeValues()
        .get(":expected").n());
    assertEquals("4", action(0).update().expressionAttributeValues()
        .get(":revision").n());
    assertEquals("WS#w-1#BOARDNAME#compras",
        action(1).delete().key().get("pk").s());
    assertEquals("WS#w-1#BOARDNAME#vendas",
        action(2).put().item().get("pk").s());
    assertEquals("attribute_not_exists(pk)",
        action(2).put().conditionExpression());
  }

  @Test
  void removesTheDoneColumnWhenTheBoardLosesIt() {
    dynamo.acceptsWrites();
    Board read = purchases();

    await(boards.save(read, read.clearDoneColumn(BY), CONTEXT));

    String update = action(0).update().updateExpression();
    assertTrue(update.endsWith(" REMOVE #doneColumnId, #labels"), update);
    assertFalse(update.contains(":doneColumnId"), update);
  }

  @Test
  void keepsTheNameReservedWhenTheNameDoesNotChange() {
    dynamo.acceptsWrites();
    Board read = purchases();

    await(boards.save(read, read.changeCodePrefix(new CodePrefix("CP"), BY),
        CONTEXT));

    assertEquals(3, dynamo.transaction().transactItems().size());
  }

  @Test
  void refusesASaveOverAStaleRevision() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE, NONE, NONE, NONE));
    Board read = purchases();

    BoardError error = refusal(
        boards.save(read, read.rename("Vendas", BY), CONTEXT));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void refusesARenameToANameAlreadyTaken() {
    dynamo.refusesWrites(canceled(NONE, NONE, CONDITION_FAILED, NONE, NONE));
    Board read = purchases();

    BoardError error = refusal(
        boards.save(read, read.rename("Vendas", BY), CONTEXT));

    assertEquals(Code.CONFLICT, error.code());
  }

  @Test
  void keepsACancellationForAnotherReason() {
    TransactionCanceledException busy = canceled(NONE, "ThrottlingError");
    dynamo.refusesWrites(busy);
    Uni<Board> creating = boards.create(
        Board.create(ID, "Compras", CodePrefix.standard(), BY), CONTEXT);

    TransactionCanceledException kept = assertThrows(
        TransactionCanceledException.class, () -> await(creating));

    assertSame(busy, kept);
  }

  @Test
  void deletesTheBoardWithItsPartitionAndItsName() {
    dynamo.queryPages(QueryResponse.builder()
        .items(List.of(keyRow(PARTITION, "BOARD"),
            keyRow(PARTITION, "COLUMN#c-1")))
        .build());
    dynamo.acceptsWrites();

    await(boards.delete(deletion(), CONTEXT));

    QueryRequest partition = dynamo.queries().get(0);
    assertTrue(partition.consistentRead());
    assertEquals(5, dynamo.transaction().transactItems().size());
    assertEquals("BOARD", action(0).delete().key().get("sk").s());
    assertEquals("#revision = :revision AND #cardCount = :none",
        action(0).delete().conditionExpression());
    assertEquals("WS#w-1#BOARDNAME#compras",
        action(1).delete().key().get("pk").s());
    assertEquals("COLUMN#c-1", action(2).delete().key().get("sk").s());
  }

  @Test
  void refusesADeletionWhenTheBoardChangedSinceTheRead() {
    dynamo.queryPages(QueryResponse.builder()
        .items(List.of(keyRow(PARTITION, "BOARD"))).build());
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE));

    BoardError error = refusal(boards.delete(deletion(), CONTEXT));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void listsAPageByNameWithTheCursorOfTheLastBoard() {
    Board purchases = purchases();
    Map<String, AttributeValue> lastKey = Map.of("gsi2sk",
        AttributeValue.fromS("NAME#compras#b-1"));
    dynamo.queryPages(QueryResponse.builder()
        .items(List.of(stored(purchases))).lastEvaluatedKey(lastKey).build());

    Boards.Results found = await(
        boards.list(WORKSPACE, new Boards.Listing(null, 20)));

    assertEquals(List.of(purchases), found.boards());
    assertEquals(encoded("NAME#compras#b-1"), found.nextCursor());
    QueryRequest sent = dynamo.queries().get(0);
    assertEquals("gsi2", sent.indexName());
    assertEquals(20, sent.limit());
    assertFalse(sent.hasExclusiveStartKey());
  }

  @Test
  void resumesTheListFromTheCursor() {
    dynamo.queryPages(QueryResponse.builder().items(List.of()).build());

    Boards.Results found = await(boards.list(WORKSPACE,
        new Boards.Listing(encoded("NAME#compras#b-1"), 20)));

    assertNull(found.nextCursor());
    Map<String, AttributeValue> start = dynamo.queries().get(0)
        .exclusiveStartKey();
    assertEquals("WS#w-1#BOARDS", start.get("gsi2pk").s());
    assertEquals("NAME#compras#b-1", start.get("gsi2sk").s());
    assertEquals(PARTITION, start.get("pk").s());
    assertEquals("BOARD", start.get("sk").s());
  }

  @Test
  void refusesACursorThatIsNotBase64() {
    BoardError error = assertFails(
        boards.list(WORKSPACE, new Boards.Listing("%%%", 20)));

    assertEquals(Code.INVALID_INPUT, error.code());
  }

  @Test
  void refusesACursorThatTheListDidNotIssue() {
    BoardError error = assertFails(
        boards.list(WORKSPACE, new Boards.Listing(encoded("OTHER#b-1"), 20)));

    assertEquals(Code.INVALID_INPUT, error.code());
  }

  @Test
  void writesTheReceiptAndTheFactAfterTheBoardAndTheName() {
    dynamo.acceptsWrites();

    await(boards.create(Board.create(ID, "Compras", CodePrefix.standard(), BY),
        CONTEXT));

    Map<String, AttributeValue> receipt = action(2).put().item();
    assertEquals("WS#w-1#IDEMPOTENCY#p-ana#key-1", receipt.get("pk").s());
    assertEquals("CREATED", receipt.get("outcome").s());
    assertEquals(action(0).put().item(), receipt.get("result").m());
    assertEquals("board.created.v1", action(3).put().item().get("type").s());
    assertEquals("1", action(3).put().item().get("aggregateVersion").n());
  }

  @Test
  void writesTheReceiptOfADeletionWithoutResult() {
    dynamo.queryPages(QueryResponse.builder()
        .items(List.of(keyRow(PARTITION, "BOARD"))).build());
    dynamo.acceptsWrites();

    await(boards.delete(deletion(), CONTEXT));

    assertEquals(4, dynamo.transaction().transactItems().size());
    assertFalse(action(2).put().item().containsKey("result"));
    assertEquals("board.deleted.v1", action(3).put().item().get("type").s());
  }

  @Test
  void answersTheBoardOfTheSameRequestThatCreatedFirst() {
    Board winner = purchases();
    dynamo.refusesWrites(canceled(NONE, NONE, CONDITION_FAILED, NONE));
    dynamo.reads(ReceiptItem.of(WORKSPACE, CONTEXT, Outcome.CREATED,
        stored(winner), MockedDynamo.NOW.plusSeconds(60)));

    Board created = await(boards.create(
        Board.create(ID, "Compras", CodePrefix.standard(), BY), CONTEXT));

    assertEquals(winner, created);
  }

  @Test
  void answersTheBoardOfTheSameRequestThatSavedFirst() {
    Board winner = purchases();
    dynamo.refusesWrites(canceled(NONE, NONE, NONE, CONDITION_FAILED, NONE));
    dynamo.reads(ReceiptItem.of(WORKSPACE, CONTEXT, Outcome.CHANGED,
        stored(winner), MockedDynamo.NOW.plusSeconds(60)));
    Board read = purchases();

    Board saved = await(
        boards.save(read, read.rename("Vendas", BY), CONTEXT));

    assertEquals(winner, saved);
  }

  @Test
  void keepsTheCatalogOfLabelsAsJsonInTheBoard() {
    dynamo.acceptsWrites();
    Board read = purchases();

    Board saved = await(boards.save(read,
        read.addLabel(new LabelId("l-1"), "Urgente", Color.DANGER, BY),
        CONTEXT));

    String json = action(0).update().expressionAttributeValues()
        .get(":labels").s();
    assertEquals(saved.labels(), LabelsJson.read(json));
    assertTrue(action(0).update().updateExpression()
        .contains("#labels = :labels"));
    assertEquals(saved.labels(),
        BOARD_ITEMS.mapToItem(stored(saved)).toBoard().labels());
  }

  @Test
  void readsTheBoardWithoutLabelsAsAnEmptyCatalog() {
    dynamo.reads(stored(purchases()));

    assertEquals(BoardLabels.none(),
        await(boards.find(WORKSPACE, ID)).labels());
    assertNull(stored(purchases()).get("labels"));
  }

  @Test
  void refusesLabelsJsonThatCannotBeRead() {
    assertThrows(IllegalStateException.class,
        () -> LabelsJson.read("{not json"));
    assertEquals(new BoardLabels(
        List.of(new Label(new LabelId("l-1"), "Urgente", Color.DANGER))),
        LabelsJson.read(
            "[{\"id\":\"l-1\",\"name\":\"Urgente\",\"color\":\"danger\"}]"));
  }
}
