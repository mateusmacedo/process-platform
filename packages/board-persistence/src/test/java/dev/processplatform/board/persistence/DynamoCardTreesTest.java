package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.MockedDynamo.await;
import static dev.processplatform.board.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Archival;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardColumns;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardArchiving;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardTree;
import dev.processplatform.board.core.domain.model.CardTreeCopy;
import dev.processplatform.board.core.domain.model.CardTreeShift;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.ChildCounts;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Cards;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.model.Update;

/**
 * O índice dos filhos, o arquivamento, a restauração, a cópia e o arquivo do
 * quadro no DynamoDB. A árvore: "Mudança" (card-1) em A fazer, sob o pai
 * card-9, com o filho "Caixas" (card-2) em Fazendo.
 */
class DynamoCardTreesTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId BOARD = new BoardId("b-1");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final Revision SAVED = new Revision(2);
  private static final Authorship BY = MockedDynamo.by(WORKSPACE);
  private static final Position FIRST = Position.first();
  private static final Position SECOND = Position.after(FIRST).orElseThrow();
  private static final CardTypeId ORDER = new CardTypeId("t-pedido");
  private static final String ARCHIVE = "WS#w-1#BOARD#b-1#ARCHIVE";

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoCards cards = new DynamoCards(dynamo.enhanced,
      MockedDynamo.CONFIG, dynamo.records());

  private static Card card(String id, ColumnId column, String title,
      Optional<CardTypeId> type, Optional<String> parent,
      ChildCounts children) {
    return new Card(new CardId(id), BOARD, column, 3, FIRST, title, "", type,
        CardFieldValues.none(), List.of(), Optional.empty(), Checklist.none(),
        Optional.empty(), parent.map(CardId::new), List.of(), children, 0,
        SAVED);
  }

  private static Card move() {
    return card("card-1", TODO, "Mudança", Optional.empty(),
        Optional.of("card-9"), ChildCounts.none().entered(DOING));
  }

  private static Card boxes() {
    return card("card-2", DOING, "Caixas", Optional.of(ORDER),
        Optional.of("card-1"), ChildCounts.none());
  }

  private static Card parent() {
    return card("card-9", TODO, "Casa", Optional.empty(), Optional.empty(),
        ChildCounts.none().entered(TODO));
  }

  private static BoardColumns columns() {
    return new BoardColumns(List.of(
        new Column(TODO, BOARD, "A fazer", FIRST, Optional.empty(), false,
            false, 2, Optional.of(SECOND), SAVED),
        new Column(DOING, BOARD, "Fazendo", SECOND, Optional.empty(), false,
            false, 1, Optional.of(FIRST), SAVED)));
  }

  private static Board board() {
    return new Board(BOARD, WORKSPACE, "Compras", CodePrefix.standard(),
        BoardRules.none(), Optional.empty(), BoardLabels.none(), 8, 7, SAVED);
  }

  private static CardTree tree() {
    return new CardTree(List.of(move(), boxes()));
  }

  private static CardTreeShift archived() {
    return tree().archive(columns(), Optional.of(parent()), BY);
  }

  private static Card archivedState(Card card) {
    return CardArchiving.archiveWith(card, move(), BY).state();
  }

  private static CardTreeShift restored() {
    CardTree inArchive = new CardTree(
        List.of(archivedState(move()), archivedState(boxes())));
    return inArchive.restore(board(), columns(),
        Optional.of(archivedState(parent())), BY);
  }

  private static CardTreeCopy copied() {
    return tree().copy(board(), columns(), Optional.of(parent()), Map.of(),
        List.of(new CardId("copy-1"), new CardId("copy-2")), BY);
  }

  private static Map<String, AttributeValue> childRow(String parent,
      String child) {
    return Map.of("pk", AttributeValue.fromS("WS#w-1#CARD#" + parent), "sk",
        AttributeValue.fromS("CHILD#" + child), "childId",
        AttributeValue.fromS(child));
  }

  private static Map<String, AttributeValue> stored(Card card) {
    return row(CardItem.class, CardItem.of(WORKSPACE, card, card.revision()));
  }

  @Test
  void readsTheChildrenOfACardFromItsPartitionWithAStrongRead() {
    dynamo.queryPages(QueryResponse.builder()
        .items(List.of(childRow("card-1", "card-2"),
            childRow("card-1", "card-3")))
        .build());

    List<CardId> children = await(cards.children(WORKSPACE,
        new CardId("card-1")));

    assertEquals(List.of(new CardId("card-2"), new CardId("card-3")),
        children);
    QueryRequest sent = dynamo.queries().get(0);
    assertTrue(sent.consistentRead());
    assertTrue(sent.expressionAttributeValues()
        .containsValue(AttributeValue.fromS("CHILD#")));
    assertTrue(sent.expressionAttributeValues()
        .containsValue(AttributeValue.fromS("WS#w-1#CARD#card-1")));
  }

  @Test
  void archivesTheTreeWithTheColumnsAndTheParentInOneTransaction() {
    dynamo.acceptsWrites();

    Card saved = await(cards.shift(WORKSPACE, archived(),
        MockedDynamo.CONTEXT));

    assertEquals(SAVED.next(), saved.revision());
    assertTrue(saved.isArchived());
    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(10, actions.size());
    Map<String, AttributeValue> root = actions.get(0).put().item();
    assertEquals(ARCHIVE, root.get("gsi1pk").s());
    assertTrue(root.get("gsi1sk").s().endsWith("#card-1"));
    assertEquals(MockedDynamo.NOW.toString(), root.get("archivedAt").s());
    assertEquals("card-1", root.get("archivedWith").s());
    Map<String, AttributeValue> descendant = actions.get(1).put().item();
    assertFalse(descendant.containsKey("gsi1pk"));
    assertFalse(descendant.containsKey("gsi1sk"));
    assertEquals("card-1", descendant.get("archivedWith").s());
    assertEquals("1", actions.get(2).put().item().get("occupancy").n());
    assertEquals("0", actions.get(3).put().item().get("occupancy").n());
    assertEquals("WS#w-1#CARD#card-9", actions.get(4).put().item().get("pk")
        .s());
    assertFalse(actions.get(4).put().item().containsKey("children"));
    Map<String, AttributeValue> fact = actions.get(8).put().item();
    assertEquals("card.archived.v1", fact.get("type").s());
    assertEquals("card-2", fact.get("aggregateId").s());
    assertEquals("3", fact.get("aggregateVersion").n());
  }

  @Test
  void restoresTheTreeAndUnlinksTheRootFromTheReleasedParent() {
    dynamo.acceptsWrites();

    await(cards.shift(WORKSPACE, restored(), MockedDynamo.CONTEXT));

    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    Map<String, AttributeValue> root = actions.get(0).put().item();
    assertEquals("WS#w-1#BOARD#b-1#COLUMN#c-todo", root.get("gsi1pk").s());
    assertFalse(root.containsKey("archivedAt"));
    assertFalse(root.containsKey("parentId"));
    assertEquals("WS#w-1#CARD#card-9",
        actions.get(4).delete().key().get("pk").s());
    assertEquals("CHILD#card-1", actions.get(4).delete().key().get("sk").s());
    assertEquals("card.restored.v1",
        actions.get(6).put().item().get("type").s());
    assertEquals("card.parent-changed.v1",
        actions.get(8).put().item().get("type").s());
  }

  @Test
  void refusesTheShiftWhenACardAColumnOrTheParentChanged() {
    dynamo.refusesWrites(MockedDynamo.canceled(MockedDynamo.NONE,
        MockedDynamo.NONE, MockedDynamo.CONDITION_FAILED));

    BoardError error = assertThrows(BoardError.class,
        () -> await(cards.shift(WORKSPACE, archived(), MockedDynamo.CONTEXT)));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void keepsACancellationOfTheShiftForAnotherReason() {
    TransactionCanceledException busy = MockedDynamo
        .canceled("ThrottlingError");
    dynamo.refusesWrites(busy);
    Uni<Card> shifting = cards.shift(WORKSPACE, archived(),
        MockedDynamo.CONTEXT);

    TransactionCanceledException kept = assertThrows(
        TransactionCanceledException.class, () -> await(shifting));

    assertSame(busy, kept);
  }

  @Test
  void answersTheRootOfTheSameRequestThatArchivedFirst() {
    Card winner = archivedState(move());
    dynamo.refusesWrites(MockedDynamo.canceled(MockedDynamo.NONE,
        MockedDynamo.NONE, MockedDynamo.NONE, MockedDynamo.NONE,
        MockedDynamo.NONE, MockedDynamo.CONDITION_FAILED));
    dynamo.reads(ReceiptItem.of(WORKSPACE, MockedDynamo.CONTEXT,
        Outcome.CHANGED, stored(winner), MockedDynamo.NOW.plusSeconds(60)));

    Card saved = await(cards.shift(WORKSPACE, archived(),
        MockedDynamo.CONTEXT));

    assertEquals(winner, saved);
  }

  @Test
  void copiesTheTreeWithTheBoardColumnsParentTypesAndChildLinks() {
    dynamo.acceptsWrites();

    Card saved = await(cards.copy(WORKSPACE, copied(), MockedDynamo.CONTEXT));

    assertEquals(new CardId("copy-1"), saved.id());
    assertEquals(new Revision(1), saved.revision());
    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(18, actions.size());
    assertEquals("attribute_not_exists(pk)",
        actions.get(0).put().conditionExpression());
    assertEquals("copy-1", actions.get(1).put().item().get("parentId").s());
    Update numbering = actions.get(2).update();
    assertEquals("2",
        numbering.expressionAttributeValues().get(":count").n());
    assertEquals("8",
        numbering.expressionAttributeValues().get(":number").n());
    assertEquals("10", numbering.expressionAttributeValues().get(":next").n());
    assertEquals("WS#w-1#CARD#card-9",
        actions.get(5).put().item().get("pk").s());
    Update usage = actions.get(6).update();
    assertEquals("TYPE#t-pedido", usage.key().get("sk").s());
    assertEquals("1", usage.expressionAttributeValues().get(":delta").n());
    Map<String, AttributeValue> rootLink = actions.get(7).put().item();
    assertEquals("WS#w-1#CARD#card-9", rootLink.get("pk").s());
    assertEquals("CHILD#copy-1", rootLink.get("sk").s());
    Map<String, AttributeValue> childLink = actions.get(8).put().item();
    assertEquals("WS#w-1#CARD#copy-1", childLink.get("pk").s());
    assertEquals("CHILD#copy-2", childLink.get("sk").s());
    Map<String, AttributeValue> created = actions.get(10).put().item();
    assertEquals("card.created.v1", created.get("type").s());
    assertEquals("1", created.get("aggregateVersion").n());
    assertEquals("card.copied.v1",
        actions.get(12).put().item().get("type").s());
  }

  @Test
  void refusesTheCopyWhenTheBoardOrAColumnChanged() {
    dynamo.refusesWrites(MockedDynamo.canceled(MockedDynamo.NONE,
        MockedDynamo.NONE, MockedDynamo.CONDITION_FAILED));

    BoardError error = assertThrows(BoardError.class,
        () -> await(cards.copy(WORKSPACE, copied(), MockedDynamo.CONTEXT)));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void answersTheCopyOfTheSameRequestThatCopiedFirst() {
    Card winner = copied().root().state();
    dynamo.refusesWrites(MockedDynamo.canceled(MockedDynamo.NONE,
        MockedDynamo.NONE, MockedDynamo.NONE, MockedDynamo.NONE,
        MockedDynamo.NONE, MockedDynamo.NONE, MockedDynamo.NONE,
        MockedDynamo.NONE, MockedDynamo.NONE, MockedDynamo.CONDITION_FAILED));
    dynamo.reads(ReceiptItem.of(WORKSPACE, MockedDynamo.CONTEXT,
        Outcome.CREATED, stored(winner), MockedDynamo.NOW.plusSeconds(60)));

    Card saved = await(cards.copy(WORKSPACE, copied(), MockedDynamo.CONTEXT));

    assertEquals(winner, saved);
  }

  @Test
  void listsTheArchiveOfTheBoardNewestFirstFromTheIndex() {
    Card root = archivedState(move());
    Map<String, AttributeValue> last = Map.of("pk",
        AttributeValue.fromS("WS#w-1#CARD#card-1"), "sk",
        AttributeValue.fromS("CARD"), "gsi1pk", AttributeValue.fromS(ARCHIVE),
        "gsi1sk",
        AttributeValue.fromS("2026-12-05T12:00:00.000000000Z#card-1"));
    dynamo.queryPages(
        QueryResponse.builder().items(List.of(stored(root)))
            .lastEvaluatedKey(last).build(),
        QueryResponse.builder().items(List.of()).build());

    Cards.Results first = await(cards.archived(WORKSPACE,
        new Cards.ArchiveListing(BOARD, null, 1)));
    await(cards.archived(WORKSPACE,
        new Cards.ArchiveListing(BOARD, first.nextCursor(), 1)));

    assertEquals(List.of(root), first.cards());
    assertNotNull(first.nextCursor());
    QueryRequest sent = dynamo.queries().get(0);
    assertEquals("gsi1", sent.indexName());
    assertFalse(sent.scanIndexForward());
    assertTrue(sent.expressionAttributeValues()
        .containsValue(AttributeValue.fromS(ARCHIVE)));
    assertTrue(sent.exclusiveStartKey().isEmpty());
    assertFalse(sent.hasExclusiveStartKey());
    assertEquals(last, dynamo.queries().get(1).exclusiveStartKey());
  }

  @Test
  void refusesAnArchiveCursorItDidNotIssue() {
    BoardError error = assertThrows(BoardError.class,
        () -> await(cards.archived(WORKSPACE,
            new Cards.ArchiveListing(BOARD, "não-é-base64", 20))));

    assertEquals(Code.INVALID_INPUT, error.code());
  }

  @Test
  void readsTheArchivalBackFromTheItem() {
    Card root = archivedState(move());
    Card descendant = archivedState(boxes());

    assertEquals(root, CardItem.of(WORKSPACE, root, SAVED).toCard());
    assertEquals(descendant,
        CardItem.of(WORKSPACE, descendant, SAVED).toCard());
    assertEquals(Optional.of(new Archival(MockedDynamo.NOW,
        new CardId("card-1"))), descendant.archival());
    assertNull(CardItem.of(WORKSPACE, descendant, SAVED).getGsi1pk());
  }
}
