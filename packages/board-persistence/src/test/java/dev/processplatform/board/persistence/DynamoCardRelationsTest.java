package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.MockedDynamo.assertFails;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static dev.processplatform.board.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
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
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.ChildCounts;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.RelationChange;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * A relação gravada nas duas pontas, numa transação: "Notebook" (card-1) no
 * quadro "Compras", na revisão 2, e "Admissão" (card-2) no quadro "Pessoas",
 * na revisão 5.
 */
class DynamoCardRelationsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId PURCHASES = new BoardId("b-compras");
  private static final BoardId PEOPLE = new BoardId("b-pessoas");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final Authorship BY = MockedDynamo.by(WORKSPACE);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoCards cards = new DynamoCards(dynamo.enhanced,
      MockedDynamo.CONFIG, dynamo.records());

  private static Board board(BoardId id, String name, CodePrefix prefix) {
    return new Board(id, WORKSPACE, name, prefix, BoardRules.none(),
        Optional.empty(), BoardLabels.none(), 9, 8, new Revision(1));
  }

  private static Card card(String id, BoardId board, String title,
      long revision, List<CardId> relations) {
    return new Card(new CardId(id), board, TODO, 3, Position.first(), title,
        "", Optional.empty(), CardFieldValues.none(), List.of(),
        Optional.empty(), Checklist.none(), Optional.empty(), Optional.empty(),
        List.of(), relations, ChildCounts.none(), 0, Optional.empty(),
        new Revision(revision));
  }

  private static Card notebook() {
    return card("card-1", PURCHASES, "Notebook", 2, List.of());
  }

  private static Card hiring() {
    return card("card-2", PEOPLE, "Admissão", 5, List.of());
  }

  private static RelationChange link() {
    return RelationChange.link(notebook(),
        board(PURCHASES, "Compras", CodePrefix.standard()), hiring(),
        board(PEOPLE, "Pessoas", new CodePrefix("PES")), BY);
  }

  @Test
  void writesBothEndsOverTheirRevisionsWithTheFactsOfEach() {
    dynamo.acceptsWrites();

    Card related = await(cards.relate(WORKSPACE, link(), MockedDynamo.CONTEXT));

    assertEquals(new Revision(3), related.revision());
    assertEquals(List.of(new CardId("card-2")), related.relations());
    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(7, actions.size());
    Map<String, AttributeValue> card = actions.get(0).put().item();
    assertEquals("WS#w-1#CARD#card-1", card.get("pk").s());
    assertEquals(List.of("card-2"), texts(card.get("relatedTo")));
    assertEquals("3", card.get("revision").n());
    assertTrue(actions.get(0).put().conditionExpression()
        .contains("= :revision"));
    Map<String, AttributeValue> other = actions.get(1).put().item();
    assertEquals("WS#w-1#CARD#card-2", other.get("pk").s());
    assertEquals(List.of("card-1"), texts(other.get("relatedTo")));
    assertEquals("6", other.get("revision").n());
    assertTrue(actions.get(1).put().conditionExpression()
        .contains("= :revision"));
    Map<String, AttributeValue> first = actions.get(3).put().item();
    Map<String, AttributeValue> second = actions.get(5).put().item();
    assertEquals("card.relation-added.v1", first.get("type").s());
    assertEquals("3", first.get("aggregateVersion").n());
    assertEquals("card-2", second.get("aggregateId").s());
    assertEquals("6", second.get("aggregateVersion").n());
    assertTrue(second.get("body").s().contains("\"code\":\"QD-3\""));
  }

  @Test
  void refusesTheRelationWhenTheSecondEndChanged() {
    dynamo.refusesWrites(MockedDynamo.canceled(MockedDynamo.NONE,
        MockedDynamo.CONDITION_FAILED, MockedDynamo.NONE, MockedDynamo.NONE,
        MockedDynamo.NONE, MockedDynamo.NONE, MockedDynamo.NONE));

    BoardError error = assertFails(
        cards.relate(WORKSPACE, link(), MockedDynamo.CONTEXT));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void keepsACancellationOfTheRelationForAnotherReason() {
    TransactionCanceledException busy = MockedDynamo
        .canceled("ThrottlingError");
    dynamo.refusesWrites(busy);
    Uni<Card> relating = cards.relate(WORKSPACE, link(), MockedDynamo.CONTEXT);

    TransactionCanceledException kept = assertThrows(
        TransactionCanceledException.class, () -> await(relating));

    assertSame(busy, kept);
  }

  @Test
  void answersTheCardOfTheSameRequestThatRelatedFirst() {
    Card winner = card("card-1", PURCHASES, "Notebook", 3,
        List.of(new CardId("card-2")));
    dynamo.refusesWrites(MockedDynamo.canceled(MockedDynamo.NONE,
        MockedDynamo.NONE, MockedDynamo.CONDITION_FAILED));
    dynamo.reads(ReceiptItem.of(WORKSPACE, MockedDynamo.CONTEXT,
        Outcome.CHANGED,
        row(CardItem.class, CardItem.of(WORKSPACE, winner, winner.revision())),
        MockedDynamo.NOW.plusSeconds(60)));

    Card related = await(cards.relate(WORKSPACE, link(), MockedDynamo.CONTEXT));

    assertEquals(winner, related);
  }

  @Test
  void readsTheRelationsBackFromTheItem() {
    Card related = card("card-1", PURCHASES, "Notebook", 2,
        List.of(new CardId("card-2"), new CardId("card-4")));
    dynamo.reads(row(CardItem.class,
        CardItem.of(WORKSPACE, related, related.revision())));

    Card found = await(cards.find(WORKSPACE, new CardId("card-1")));

    assertEquals(related.relations(), found.relations());
  }

  @Test
  void leavesTheRelationsOutOfTheItemWhenThereAreNone() {
    CardItem item = CardItem.of(WORKSPACE, notebook(), new Revision(2));

    assertNull(item.getRelatedTo());
  }

  private static List<String> texts(AttributeValue list) {
    return list.l().stream().map(AttributeValue::s).toList();
  }
}
