package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.board.persistence.MockedDynamo.CONTEXT;
import static dev.processplatform.board.persistence.MockedDynamo.NONE;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static dev.processplatform.board.persistence.MockedDynamo.canceled;
import static dev.processplatform.board.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BindingFact.BindingActivated;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BindingTrigger;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.CardTypeMatch;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.EventStartClaim;
import dev.processplatform.board.core.domain.model.ManualColumnChanges;
import dev.processplatform.board.core.domain.model.MilestoneColumn;
import dev.processplatform.board.core.domain.model.ProcessVersionRef;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

class DynamoBindingsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId BOARD = new BoardId("b-1");
  private static final BindingKey REVIEW = new BindingKey("contract-review");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final ColumnId DONE = new ColumnId("c-done");
  private static final Authorship BY = MockedDynamo.by(WORKSPACE);
  private static final BindingTerms PLAIN = new BindingTerms(
      new BindingTrigger.ByColumn(TODO, CardTypeMatch.any()),
      new ProcessVersionRef("proc-1", 5), List.of(), List.of(),
      ManualColumnChanges.ALLOWED);
  private static final BindingTerms FULL = new BindingTerms(
      new BindingTrigger.ByColumn(TODO,
          CardTypeMatch.of(new CardTypeId("t-pedido"))),
      new ProcessVersionRef("proc-1", 6),
      List.of(new MilestoneColumn("Em análise", DOING),
          new MilestoneColumn("Aprovado", DONE)),
      List.of(DOING, DONE), ManualColumnChanges.BLOCKED);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoBindings bindings = new DynamoBindings(dynamo.enhanced,
      MockedDynamo.CONFIG, dynamo.records());

  private static BoardBindingVersion version(int number, BindingTerms terms) {
    return new BoardBindingVersion(BOARD, REVIEW, number, terms, "p-ana",
        MockedDynamo.NOW);
  }

  private static Change<BoardBindingVersion> activated(int number,
      BindingTerms terms) {
    BoardBindingVersion binding = version(number, terms);
    return Change.of(binding,
        new BindingActivated(BY.occurrence(binding.aggregateId()), "b-1",
            "contract-review", number, "proc-1", 5, "column"));
  }

  private TransactWriteItem action(int index) {
    return dynamo.transaction().transactItems().get(index);
  }

  @Test
  void readsTheBindingsInUseOfTheBoardWithAStrongRead() {
    BoardBindingVersion inUse = version(2, FULL);
    dynamo.queryPages(QueryResponse.builder()
        .items(List.of(row(BindingItem.class,
            BindingItem.inUse(WORKSPACE, inUse))))
        .build());

    List<BoardBindingVersion> found = await(
        bindings.current(WORKSPACE, BOARD));

    assertEquals(List.of(inUse), found);
    QueryRequest sent = dynamo.queries().get(0);
    assertTrue(sent.consistentRead());
    assertTrue(sent.expressionAttributeValues()
        .containsValue(AttributeValue.fromS("BINDING#")));
  }

  @Test
  void leavesTheEmptyPartsOutOfTheItem() {
    Map<String, AttributeValue> item = row(BindingItem.class,
        BindingItem.inUse(WORKSPACE, version(1, PLAIN)));

    assertFalse(item.containsKey("cardTypeId"));
    assertFalse(item.containsKey("guardedColumnIds"));
    assertEquals("[]", item.get("milestones").s());
    assertEquals("any", item.get("cardTypeMatch").s());
    assertEquals(version(1, PLAIN), DynamoBindings.BINDING_SCHEMA
        .mapToItem(item).toBinding());
  }

  @Test
  void activatesTheFirstVersionWhereNoneIsInUse() {
    dynamo.acceptsWrites();

    BoardBindingVersion saved = await(
        bindings.activate(WORKSPACE, activated(1, FULL),
            EventStartClaim.Changes.none(), CONTEXT));

    assertEquals(version(1, FULL), saved);
    assertEquals(8, dynamo.transaction().transactItems().size());
    Map<String, AttributeValue> inUse = action(0).put().item();
    assertEquals("WS#w-1#BOARD#b-1", inUse.get("pk").s());
    assertEquals("BINDING#contract-review", inUse.get("sk").s());
    assertEquals("1", inUse.get("revision").n());
    assertEquals("attribute_not_exists(pk)",
        action(0).put().conditionExpression());
    assertEquals("BINDINGVERSION#contract-review#0000000001",
        action(1).put().item().get("sk").s());
    assertEquals("attribute_not_exists(pk)",
        action(1).put().conditionExpression());
    assertEquals(inUse, action(6).put().item().get("result").m());
    Map<String, AttributeValue> event = action(7).put().item();
    assertEquals("binding.activated.v1", event.get("type").s());
    assertEquals("b-1/contract-review", event.get("aggregateId").s());
    assertEquals("1", event.get("aggregateVersion").n());
  }

  @Test
  void activatesTheNextVersionOverTheVersionInUse() {
    dynamo.acceptsWrites();

    await(bindings.activate(WORKSPACE, activated(3, PLAIN),
        EventStartClaim.Changes.none(), CONTEXT));

    assertTrue(action(0).put().conditionExpression().contains("= :revision"));
    assertEquals("2",
        action(0).put().expressionAttributeValues().get(":revision").n());
    assertEquals("BINDINGVERSION#contract-review#0000000003",
        action(1).put().item().get("sk").s());
  }

  @Test
  void refusesTheActivationWhenAnotherWroteFirst() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE, NONE, NONE));
    Uni<BoardBindingVersion> overInUse = bindings.activate(WORKSPACE,
        activated(2, PLAIN),
        EventStartClaim.Changes.none(), CONTEXT);

    BoardError inUse = assertThrows(BoardError.class, () -> await(overInUse));

    assertEquals(Code.PRECONDITION_FAILED, inUse.code());
  }

  @Test
  void refusesTheVersionThatAnotherActivationKept() {
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED, NONE, NONE));
    Uni<BoardBindingVersion> overKept = bindings.activate(WORKSPACE,
        activated(2, PLAIN),
        EventStartClaim.Changes.none(), CONTEXT);

    BoardError kept = assertThrows(BoardError.class, () -> await(overKept));

    assertEquals(Code.PRECONDITION_FAILED, kept.code());
  }

  @Test
  void answersTheBindingOfTheSameRequestThatWroteFirst() {
    BoardBindingVersion winner = version(2, FULL);
    dynamo.refusesWrites(
        canceled(NONE, NONE, NONE, NONE, CONDITION_FAILED, NONE));
    dynamo.reads(ReceiptItem.of(WORKSPACE, CONTEXT, Outcome.CHANGED,
        row(BindingItem.class, BindingItem.inUse(WORKSPACE, winner)),
        MockedDynamo.NOW.plusSeconds(60)));

    BoardBindingVersion saved = await(
        bindings.activate(WORKSPACE, activated(2, PLAIN),
            EventStartClaim.Changes.none(), CONTEXT));

    assertEquals(winner, saved);
  }

  @Test
  void keepsACancellationForAnotherReason() {
    TransactionCanceledException busy = canceled("ThrottlingError", NONE,
        NONE, NONE);
    dynamo.refusesWrites(busy);
    Uni<BoardBindingVersion> activating = bindings.activate(WORKSPACE,
        activated(2, PLAIN),
        EventStartClaim.Changes.none(), CONTEXT);

    TransactionCanceledException kept = assertThrows(
        TransactionCanceledException.class, () -> await(activating));

    assertSame(busy, kept);
  }

  @Test
  void refusesMilestonesStoredOutsideJson() {
    BindingItem broken = BindingItem.inUse(WORKSPACE, version(1, PLAIN));
    broken.setMilestones("{");

    assertThrows(IllegalStateException.class, broken::toBinding);
  }

  @Test
  void writesTheBindingOnlyWhileTheColumnItCitesExists() {
    dynamo.acceptsWrites();

    await(bindings.activate(WORKSPACE, activated(1, PLAIN),
        EventStartClaim.Changes.none(), MockedDynamo.CONTEXT));

    assertTrue(dynamo.transaction().transactItems().stream()
        .anyMatch(item -> item.conditionCheck() != null
            && item.conditionCheck().key().get("sk").s()
                .endsWith(TODO.value())));
  }
}
