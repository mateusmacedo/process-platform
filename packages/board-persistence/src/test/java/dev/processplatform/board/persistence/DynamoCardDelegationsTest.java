package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.CardSamples.BY;
import static dev.processplatform.board.persistence.CardSamples.COFFEE;
import static dev.processplatform.board.persistence.CardSamples.WORKSPACE;
import static dev.processplatform.board.persistence.CardSamples.coffee;
import static dev.processplatform.board.persistence.CardSamples.creation;
import static dev.processplatform.board.persistence.CardSamples.stored;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardDelegating;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardMilestones;
import dev.processplatform.board.core.domain.model.Causation;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.ProcessTask;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.TaskId;
import dev.processplatform.board.core.domain.model.TaskState;
import dev.processplatform.board.core.domain.port.out.Cards;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

class DynamoCardDelegationsTest {

  private static final TaskId TASK = new TaskId("run-1.token-3");
  private static final CardId OWNER = new CardId("card-0");
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Causation REQUEST = new Causation("evt-1",
      "correlation-run");

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoCards cards = new DynamoCards(dynamo.enhanced,
      MockedDynamo.CONFIG, dynamo.records());

  private static ProcessTask task() {
    return new ProcessTask(TASK, new RunId("run-1"), OWNER, "Revisar",
        TaskState.OPEN);
  }

  private static Cards.NewCard delegatedCreation(Optional<CardId> released) {
    Cards.NewCard plain = creation();
    return new Cards.NewCard(plain.board(), plain.column(),
        CardDelegating.delegate(plain.card(), task(), BY), plain.parent(),
        Optional.of(new Cards.DelegationClaim(TASK, released)));
  }

  private Put delegationPut() {
    for (TransactWriteItem action : dynamo.transaction().transactItems()) {
      Put put = action.put();
      if (put != null && "DELEGATION".equals(put.item().get("sk").s())) {
        return put;
      }
    }
    throw new AssertionError("a transação não grava o índice da tarefa");
  }

  @Test
  void keepsTheDelegationInTheItemOfTheChild() {
    Card child = CardDelegating.delegate(Change.none(coffee()), task(), BY)
        .state();

    Map<String, AttributeValue> item = stored(child);

    assertEquals("run-1.token-3", item.get("delegatedTaskId").s());
    assertEquals("card-0", item.get("delegatedOwnerId").s());
    assertEquals("run-1", item.get("delegatedRunId").s());
    assertEquals(child, CardSamples.CARD_ITEMS.mapToItem(item).toCard());
  }

  @Test
  void leavesTheDelegationOutOfACardThatExecutesNoStep() {
    Map<String, AttributeValue> item = stored(coffee());

    assertFalse(item.containsKey("delegatedTaskId"));
  }

  @Test
  void writesTheTaskIndexWithTheChildThatOnlyAppearsOnce() {
    dynamo.acceptsWrites();

    await(cards.create(delegatedCreation(Optional.empty()),
        MockedDynamo.CONTEXT));

    Put put = delegationPut();
    assertEquals("WS#w-1#TASK#run-1.token-3", put.item().get("pk").s());
    assertEquals("card-1", put.item().get("cardId").s());
    assertEquals("attribute_not_exists(pk)", put.conditionExpression());
  }

  @Test
  void takesTheTaskIndexFromTheChildThatLeftTheBoard() {
    dynamo.acceptsWrites();

    await(cards.create(delegatedCreation(Optional.of(new CardId("card-7"))),
        MockedDynamo.CONTEXT));

    Put put = delegationPut();
    assertEquals("#cardId = :released", put.conditionExpression());
    assertEquals("card-7",
        put.expressionAttributeValues().get(":released").s());
  }

  @Test
  void findsTheChildThatTheTaskIndexPointsTo() {
    dynamo.reads(Map.of("pk", AttributeValue.fromS("WS#w-1#TASK#run-1.token-3"),
        "sk", AttributeValue.fromS("DELEGATION"),
        "cardId", AttributeValue.fromS("card-1")));

    assertEquals(COFFEE, await(cards.delegatedTo(WORKSPACE, TASK)));
    assertEquals("WS#w-1#TASK#run-1.token-3",
        dynamo.get().key().get("pk").s());
  }

  @Test
  void findsNoChildForATaskNeverDelegated() {
    when(dynamo.client.getItem(any(GetItemRequest.class)))
        .thenReturn(CompletableFuture
            .completedFuture(GetItemResponse.builder().build()));

    assertNull(await(cards.delegatedTo(WORKSPACE, TASK)));
  }

  @Test
  void writesTheMilestoneAnswerInTheShapeOfTheSchema()
      throws JsonProcessingException {
    CardMilestones.Target target = new CardMilestones.Target(
        new RunId("run-1"), "Aprovado", new ColumnId("c-done"));
    assertEquals(JSON.readTree("{\"runId\":\"run-1\",\"cardId\":\"card-1\","
        + "\"milestone\":\"Aprovado\",\"result\":\"applied\","
        + "\"columnId\":\"c-done\"}"), JSON.readTree(
            CommandRecords.body(
                CardMilestones.applied(coffee(), target, REQUEST, BY).facts()
                    .get(0))));
    assertEquals(JSON.readTree("{\"runId\":\"run-1\",\"cardId\":\"card-1\","
        + "\"milestone\":\"Aprovado\",\"result\":\"refused\","
        + "\"columnId\":\"c-done\",\"reason\":\"column_locked\"}"),
        JSON.readTree(CommandRecords.body(CardMilestones
            .refused(coffee(), target, "column_locked", REQUEST, BY).facts()
            .get(0))));
  }
}
