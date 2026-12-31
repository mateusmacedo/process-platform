package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.CardSamples.BY;
import static dev.processplatform.board.persistence.CardSamples.SAVED;
import static dev.processplatform.board.persistence.CardSamples.TODO;
import static dev.processplatform.board.persistence.CardSamples.WORKSPACE;
import static dev.processplatform.board.persistence.CardSamples.coffee;
import static dev.processplatform.board.persistence.CardSamples.parentOf;
import static dev.processplatform.board.persistence.MockedDynamo.assertFails;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static dev.processplatform.board.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardNesting;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.ChildCounts;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

class DynamoCardParentsTest {

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoCards cards = new DynamoCards(dynamo.enhanced,
      MockedDynamo.CONFIG, dynamo.records());

  @Test
  void reparentsTheCardWithBothParentsInOneTransaction() {
    dynamo.acceptsWrites();
    Card previous = parentOf("card-8", ChildCounts.none());
    Card next = parentOf("card-9", ChildCounts.none().entered(TODO));
    Change<Card> nested = CardNesting.nestUnder(coffee(), next,
        Optional.empty(), BY);

    Card saved = await(cards.reparent(WORKSPACE, nested,
        Optional.of(previous.id()), List.of(previous, next),
        List.of(), MockedDynamo.CONTEXT));

    assertEquals(SAVED.next(), saved.revision());
    assertEquals(Optional.of(next.id()), saved.parent());
    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(8, actions.size());
    assertEquals("card-9", actions.get(0).put().item().get("parentId").s());
    assertEquals("WS#w-1#CARD#card-8",
        actions.get(1).put().item().get("pk").s());
    assertEquals("WS#w-1#CARD#card-9",
        actions.get(2).put().item().get("pk").s());
    assertEquals("WS#w-1#CARD#card-8", actions.get(3).delete().key()
        .get("pk").s());
    assertEquals("CHILD#card-1", actions.get(3).delete().key().get("sk").s());
    Map<String, AttributeValue> link = actions.get(4).put().item();
    assertEquals("WS#w-1#CARD#card-9", link.get("pk").s());
    assertEquals("CHILD#card-1", link.get("sk").s());
    assertEquals("card-1", link.get("childId").s());
    assertEquals("card.parent-changed.v1",
        actions.get(6).put().item().get("type").s());
  }

  @Test
  void refusesTheReparentWhenTheCardOrAParentChanged() {
    dynamo.refusesWrites(MockedDynamo.canceled(MockedDynamo.NONE,
        MockedDynamo.CONDITION_FAILED, MockedDynamo.NONE, MockedDynamo.NONE,
        MockedDynamo.NONE));
    Card next = parentOf("card-9", ChildCounts.none().entered(TODO));
    Change<Card> nested = CardNesting.nestUnder(coffee(), next,
        Optional.empty(), BY);

    BoardError error = assertFails(cards.reparent(WORKSPACE, nested,
        Optional.empty(), List.of(next), List.of(),
        MockedDynamo.CONTEXT));

    assertEquals(Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void keepsACancellationOfTheReparentForAnotherReason() {
    TransactionCanceledException busy = MockedDynamo
        .canceled("ThrottlingError");
    dynamo.refusesWrites(busy);
    Card next = parentOf("card-9", ChildCounts.none().entered(TODO));
    Change<Card> nested = CardNesting.nestUnder(coffee(), next,
        Optional.empty(), BY);
    Uni<Card> reparenting = cards.reparent(WORKSPACE, nested,
        Optional.empty(), List.of(next), List.of(),
        MockedDynamo.CONTEXT);

    TransactionCanceledException kept = assertThrows(
        TransactionCanceledException.class, () -> await(reparenting));

    assertSame(busy, kept);
  }

  @Test
  void answersTheCardOfTheSameRequestThatReparentedFirst() {
    Card winner = coffee();
    dynamo.refusesWrites(MockedDynamo.canceled(MockedDynamo.NONE,
        MockedDynamo.NONE, MockedDynamo.NONE, MockedDynamo.CONDITION_FAILED));
    dynamo.reads(ReceiptItem.of(WORKSPACE, MockedDynamo.CONTEXT,
        Outcome.CHANGED,
        row(CardItem.class, CardItem.of(WORKSPACE, winner, SAVED)),
        MockedDynamo.NOW.plusSeconds(60)));
    Card next = parentOf("card-9", ChildCounts.none().entered(TODO));
    Change<Card> nested = CardNesting.nestUnder(coffee(), next,
        Optional.empty(), BY);

    Card saved = await(cards.reparent(WORKSPACE, nested, Optional.empty(),
        List.of(next), List.of(),
        MockedDynamo.CONTEXT));

    assertEquals(winner, saved);
  }

  @Test
  void checksTheCardsOfThePathItDoesNotWriteAndEachOnlyOnce() {
    dynamo.acceptsWrites();
    Card next = parentOf("card-9", ChildCounts.none().entered(TODO));
    Card ancestor = parentOf("card-10", ChildCounts.none());

    await(cards.reparent(WORKSPACE,
        CardNesting.nestUnder(coffee(), next, Optional.empty(), BY),
        Optional.empty(), List.of(next), List.of(next, ancestor),
        MockedDynamo.CONTEXT));

    List<String> checked = dynamo.transaction().transactItems().stream()
        .filter(action -> action.conditionCheck() != null)
        .map(action -> action.conditionCheck().key().get("pk").s())
        .filter(pk -> pk.contains("#CARD#")).toList();
    assertEquals(List.of("WS#w-1#CARD#card-10"), checked);
  }

  @Test
  void writesABlockerOnlyWhileThePathStaysAsRead() {
    dynamo.acceptsWrites();
    Card blocker = parentOf("card-9", ChildCounts.none());

    await(cards.block(WORKSPACE,
        CardNesting.nestUnder(coffee(), blocker, Optional.empty(), BY),
        List.of(blocker), MockedDynamo.CONTEXT));

    assertEquals("WS#w-1#CARD#card-9", dynamo.transaction().transactItems()
        .get(1).conditionCheck().key().get("pk").s());
  }
}
