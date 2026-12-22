package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.MockedDynamo.CONTEXT;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static dev.processplatform.board.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardFields;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardType;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class DynamoReceiptsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final IdempotencyKey KEY = new IdempotencyKey("key-1");
  private static final Revision STORED = new Revision(2);
  private static final Instant VALID = MockedDynamo.NOW.plusSeconds(60);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoReceipts receipts = new DynamoReceipts(dynamo.client,
      MockedDynamo.CONFIG, MockedDynamo.CLOCK);

  private static Map<String, AttributeValue> receipt(Outcome outcome,
      Map<String, AttributeValue> image, Instant expiresAt) {
    return ReceiptItem.of(WORKSPACE, CONTEXT, outcome, image, expiresAt);
  }

  private Receipt found() {
    return await(receipts.find(WORKSPACE, MockedDynamo.ANA, KEY));
  }

  @Test
  void readsTheReceiptOfTheAuthorWithAStrongRead() {
    Board board = new Board(new BoardId("b-1"), WORKSPACE, "Compras",
        CodePrefix.standard(), BoardRules.none(), Optional.empty(),
        BoardLabels.none(), 1, 0,
        STORED);
    dynamo.reads(receipt(Outcome.CREATED,
        row(BoardItem.class, BoardItem.of(board, STORED)), VALID));

    Receipt receipt = found();

    assertEquals("hash-1", receipt.requestHash());
    assertEquals(Outcome.CREATED, receipt.outcome());
    assertEquals(board, receipt.result(Board.class));
    assertTrue(dynamo.get().consistentRead());
    assertEquals("WS#w-1#IDEMPOTENCY#p-ana#key-1",
        dynamo.get().key().get("pk").s());
    assertEquals("RECEIPT", dynamo.get().key().get("sk").s());
  }

  @Test
  void bringsBackTheColumnOfAColumnCommand() {
    Column column = new Column(new ColumnId("c-1"), new BoardId("b-1"),
        "A fazer", Position.first(), Optional.empty(), false, true, 0,
        Optional.empty(), STORED);
    dynamo.reads(receipt(Outcome.CHANGED,
        row(ColumnItem.class, ColumnItem.of(WORKSPACE, column, STORED)),
        VALID));

    assertEquals(column, found().result(Column.class));
  }

  @Test
  void bringsBackTheCardOfACardCommand() {
    Card card = new Card(new CardId("k-1"), new BoardId("b-1"),
        new ColumnId("c-1"), 7, Position.first(), "Comprar papel", "",
        Optional.empty(), CardFieldValues.none(), List.of(), Optional.empty(),
        Checklist.none(), Optional.empty(),
        Optional.empty(), 0, STORED);
    dynamo.reads(receipt(Outcome.CHANGED,
        row(CardItem.class, CardItem.of(WORKSPACE, card, STORED)), VALID));

    assertEquals(card, found().result(Card.class));
  }

  @Test
  void bringsBackTheTypeOfACardTypeCommand() {
    CardType type = new CardType(new CardTypeId("t-1"), new BoardId("b-1"),
        "Pedido", Color.INFO, CardFields.none(), 2,
        Instant.parse("2026-12-05T12:00:00Z"), STORED);
    dynamo.reads(receipt(Outcome.CREATED,
        row(CardTypeItem.class, CardTypeItem.of(WORKSPACE, type, STORED)),
        VALID));

    assertEquals(type, found().result(CardType.class));
  }

  @Test
  void bringsBackNoResultForADeletion() {
    dynamo.reads(receipt(Outcome.DELETED, null, VALID));

    Receipt receipt = found();

    assertEquals(Outcome.DELETED, receipt.outcome());
    assertNull(receipt.result());
  }

  @Test
  void answersNullWhenTheKeyWasNotUsed() {
    dynamo.reads(null);

    assertNull(found());
  }

  @Test
  void ignoresAnExpiredReceiptThatTheTtlDidNotRemoveYet() {
    dynamo.reads(receipt(Outcome.DELETED, null, MockedDynamo.NOW));

    assertNull(found());
  }
}
