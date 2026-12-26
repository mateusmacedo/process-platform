package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.CardSamples.BOARD;
import static dev.processplatform.board.persistence.CardSamples.BY;
import static dev.processplatform.board.persistence.CardSamples.SAVED;
import static dev.processplatform.board.persistence.CardSamples.WORKSPACE;
import static dev.processplatform.board.persistence.CardSamples.coffee;
import static dev.processplatform.board.persistence.CardSamples.stored;
import static dev.processplatform.board.persistence.CardSamples.toDoing;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BindingTrigger;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardMove;
import dev.processplatform.board.core.domain.model.CardRunning;
import dev.processplatform.board.core.domain.model.CardTypeMatch;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.ManualColumnChanges;
import dev.processplatform.board.core.domain.model.MilestoneColumn;
import dev.processplatform.board.core.domain.model.ProcessVersionRef;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunTrigger;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

class DynamoCardRunsTest {

  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final BoardBindingVersion REVIEW = new BoardBindingVersion(
      BOARD, new BindingKey("contract-review"), 3,
      new BindingTerms(new BindingTrigger.ByColumn(DOING, CardTypeMatch.any()),
          new ProcessVersionRef("proc-1", 5),
          List.of(new MilestoneColumn("Aprovado", DOING)), List.of(),
          ManualColumnChanges.ALLOWED),
      "p-ana", MockedDynamo.NOW);

  private static final ObjectMapper JSON = new ObjectMapper();

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoCards cards = new DynamoCards(dynamo.enhanced,
      MockedDynamo.CONFIG, dynamo.records());

  private static Change<Card> reserved(Card card) {
    return CardRunning.reserve(card,
        new CardRunning.Start(new RunId("run-1"), REVIEW, RunTrigger.COLUMN),
        MockedDynamo.CONTEXT, BY);
  }

  @Test
  void keepsTheReservationInTheItemOfTheCard() {
    Card running = reserved(coffee()).state();

    Map<String, AttributeValue> item = stored(running);

    assertEquals("run-1", item.get("runId").s());
    assertTrue(item.get("runReservation").s().contains("contract-review"));
    assertEquals(running, CardSamples.CARD_ITEMS.mapToItem(item).toCard());
  }

  @Test
  void leavesTheReservationOutOfTheCardWithoutRun() {
    Map<String, AttributeValue> item = stored(coffee());

    assertFalse(item.containsKey("runId"));
    assertFalse(item.containsKey("runReservation"));
    assertTrue(CardSamples.CARD_ITEMS.mapToItem(item).toCard().run()
        .isEmpty());
  }

  @Test
  void refusesAReservationStoredOutsideJson() {
    CardItem broken = CardItem.of(WORKSPACE, reserved(coffee()).state(),
        SAVED);
    broken.setRunReservation("{");
    CardItem missing = CardItem.of(WORKSPACE, reserved(coffee()).state(),
        SAVED);
    missing.setRunReservation(null);
    CardItem unknownTrigger = CardItem.of(WORKSPACE,
        reserved(coffee()).state(), SAVED);
    unknownTrigger.setRunReservation(unknownTrigger.getRunReservation()
        .replace("\"column\"", "\"timer\""));

    assertThrows(IllegalStateException.class, broken::toCard);
    assertThrows(IllegalStateException.class, missing::toCard);
    assertThrows(IllegalStateException.class, unknownTrigger::toCard);
  }

  @Test
  void writesTheMoveTheReservationAndTheStartRequestTogether()
      throws JsonProcessingException {
    dynamo.acceptsWrites();
    CardMove move = toDoing().andThen(DynamoCardRunsTest::reserved);

    Card moved = await(cards.move(WORKSPACE, move, MockedDynamo.CONTEXT));

    assertEquals("run-1", moved.run().orElseThrow().run().value());
    List<TransactWriteItem> actions = dynamo.transaction().transactItems();
    assertEquals(8, actions.size());
    assertEquals("run-1", actions.get(0).put().item().get("runId").s());
    Map<String, AttributeValue> request = actions.get(6).put().item();
    assertEquals("run.start-requested.v1", request.get("type").s());
    assertEquals("card-1", request.get("aggregateId").s());
    assertEquals("3", request.get("aggregateVersion").n());
    assertEquals("key-1", request.get("causationId").s());
    assertEquals("board", request.get("origin").s());
    assertEquals(JSON.readTree("{\"runId\":\"run-1\",\"cardId\":\"card-1\","
        + "\"boardId\":\"b-1\",\"bindingKey\":\"contract-review\","
        + "\"bindingVersion\":3,\"processId\":\"proc-1\","
        + "\"processVersion\":5,\"milestones\":[\"Aprovado\"],"
        + "\"trigger\":\"column\"}"), JSON.readTree(request.get("body").s()));
    assertTrue(actions.get(7).put().item().get("sk").s()
        .startsWith("ACTIVITY#"));
  }
}
