package dev.processplatform.board.persistence;

import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import io.smallrye.mutiny.Uni;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.ArgumentMatchers.any;
import static dev.processplatform.board.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.board.persistence.MockedDynamo.CONFIG;
import static dev.processplatform.board.persistence.MockedDynamo.CONTEXT;
import static dev.processplatform.board.persistence.MockedDynamo.NONE;
import static dev.processplatform.board.persistence.MockedDynamo.NOW;
import static dev.processplatform.board.persistence.MockedDynamo.assertFails;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static dev.processplatform.board.persistence.MockedDynamo.by;
import static dev.processplatform.board.persistence.MockedDynamo.canceled;
import static dev.processplatform.board.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.Automation.Definition;
import dev.processplatform.board.core.domain.model.AutomationAction;
import dev.processplatform.board.core.domain.model.AutomationAction.CardSubject;
import dev.processplatform.board.core.domain.model.AutomationAction.ColumnTarget;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.AutomationScope;
import dev.processplatform.board.core.domain.model.AutomationTrigger;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.ScheduledAutomation;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemResponse;

class DynamoAutomationsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId BOARD = new BoardId("b-1");
  private static final AutomationId RULE = new AutomationId("a-1");
  private static final Revision SAVED = new Revision(2);
  private static final Authorship BY = by(WORKSPACE);
  private static final Definition DEFINITION = new Definition("Regra", true,
      new AutomationTrigger.Event("card.moved", 1), Optional.empty(),
      List.of(new AutomationAction.MoveCard(CardSubject.EVENT_CARD,
          new ColumnTarget.Fixed(new ColumnId("c-doing")))));

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoAutomations automations = new DynamoAutomations(
      dynamo.enhanced, CONFIG, dynamo.records());

  private static Automation rule(Revision revision) {
    return new Automation(RULE, BOARD, WORKSPACE, AutomationScope.BOARD,
        DEFINITION, NOW, "p-ana", NOW, "p-ana", revision);
  }

  private TransactWriteItem action(int index) {
    return dynamo.transaction().transactItems().get(index);
  }

  @Test
  void listsTheAutomationsOfTheBoardWithTheirDefinition() {
    dynamo.queryPages(QueryResponse.builder().items(List.of(
        row(AutomationItem.class, AutomationItem.of(WORKSPACE, rule(SAVED),
            SAVED))))
        .build());

    List<Automation> found = await(automations.of(WORKSPACE, BOARD));

    assertEquals(List.of(rule(SAVED)), found);
    QueryRequest sent = dynamo.queries().get(0);
    assertTrue(sent.consistentRead());
    assertTrue(sent.expressionAttributeValues()
        .containsValue(AttributeValue.fromS("AUTOMATION#")));
  }

  @Test
  void findsTheAutomationByItsKeyOrAnswersNothing() {
    dynamo.reads(row(AutomationItem.class, AutomationItem.of(WORKSPACE,
        rule(SAVED), SAVED)));

    assertEquals(rule(SAVED), await(automations.find(WORKSPACE, BOARD, RULE)));
    GetItemRequest sent = dynamo.get();
    assertEquals("AUTOMATION#a-1", sent.key().get("sk").s());

    dynamo.reads(Map.of());
    assertNull(await(automations.find(WORKSPACE, BOARD, RULE)));
  }

  @Test
  void createsTheAutomationOnlyWhenItIsAbsent() {
    dynamo.acceptsWrites();

    Automation created = await(automations.create(WORKSPACE,
        Automation.create(RULE, BOARD, WORKSPACE, DEFINITION, BY),
        CONTEXT));

    assertEquals(new Revision(1), created.revision());
    assertEquals("attribute_not_exists(pk)",
        action(0).put().conditionExpression());
    assertEquals("AUTOMATION#a-1", action(0).put().item().get("sk").s());
    assertEquals("automation.created.v1",
        action(2).put().item().get("type").s());
  }

  @Test
  void savesOverTheRevisionReadAndRefusesAStaleOne() {
    dynamo.acceptsWrites();
    Automation changed = rule(SAVED).redefine(new Definition("Nova", true,
        DEFINITION.trigger(), Optional.empty(), DEFINITION.actions()), BY)
        .state();

    Automation saved = await(automations.save(WORKSPACE, Change.of(changed,
        Automation.create(RULE, BOARD, WORKSPACE, DEFINITION, BY).facts()
            .get(0)),
        CONTEXT));

    assertEquals(SAVED.next(), saved.revision());
    assertEquals("#revision = :revision",
        action(0).put().conditionExpression());

    dynamo.refusesWrites(canceled(CONDITION_FAILED, NONE, NONE));
    BoardError error = assertFails(automations.save(WORKSPACE,
        Change.of(changed, Automation
            .create(RULE, BOARD, WORKSPACE, DEFINITION, BY).facts().get(0)),
        CONTEXT));
    assertEquals(BoardError.Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void removesTheAutomationOnlyWhileItsRevisionIsTheOneRead() {
    dynamo.acceptsWrites();

    await(automations.delete(WORKSPACE, rule(SAVED).remove(BY), CONTEXT));

    assertEquals("AUTOMATION#a-1", action(0).delete().key().get("sk").s());
    assertEquals("#revision = :revision",
        action(0).delete().conditionExpression());
  }

  @Test
  void answersTheAutomationOfTheSameRequestThatWroteFirst() {
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED));
    dynamo.reads(ReceiptItem.of(WORKSPACE, CONTEXT, Outcome.CHANGED,
        row(AutomationItem.class, AutomationItem.of(WORKSPACE, rule(SAVED),
            SAVED)),
        MockedDynamo.NOW.plusSeconds(60)));

    assertEquals(rule(SAVED), await(automations.save(WORKSPACE,
        Change.none(rule(SAVED)), CONTEXT)));
  }

  @Test
  void passesAnUnexpectedCancellationThrough() {
    dynamo.refusesWrites(canceled(NONE, "ThrottlingError"));

    assertThrows(Exception.class, () -> await(automations.save(WORKSPACE,
        Change.none(rule(SAVED)), CONTEXT)));
  }

  @Test
  void listsTheScheduledAutomationsThatAreDue() {
    Automation scheduled = scheduled(NOW);
    dynamo.queryPages(QueryResponse.builder().items(List.of(row(
        AutomationItem.class, AutomationItem.of(WORKSPACE, scheduled, SAVED))))
        .build());

    List<ScheduledAutomation> due = await(automations.dueSchedules(
        NOW.plusSeconds(600), 50));

    assertEquals(List.of(new ScheduledAutomation(WORKSPACE, BOARD, RULE,
        NOW.plusSeconds(300))), due);
    QueryRequest sent = dynamo.queries().get(0);
    assertEquals("gsi6", sent.indexName());
    assertTrue(sent.expressionAttributeValues()
        .containsValue(AttributeValue.fromS("SCHEDULE")));
    assertTrue(sent.expressionAttributeValues()
        .containsValue(AttributeValue.fromS("2026-12-05T12:10:00Z")));
  }

  @Test
  void advancesTheScheduleWhileItIsTheOneRead() {
    dynamo.answersUpdates(List.of(CompletableFuture.completedFuture(
        UpdateItemResponse.builder().build())));
    ScheduledAutomation due = new ScheduledAutomation(WORKSPACE, BOARD, RULE,
        NOW.plusSeconds(300));

    assertTrue(await(automations.advanceSchedule(due,
        NOW.plusSeconds(600))));

    UpdateItemRequest sent = dynamo.updated();
    assertEquals("#gsi6sk = :expected", sent.conditionExpression());
    assertTrue(sent.expressionAttributeValues()
        .containsValue(AttributeValue.fromS("2026-12-05T12:05:00Z")));
    assertTrue(sent.expressionAttributeValues()
        .containsValue(AttributeValue.fromS("2026-12-05T12:10:00Z")));
  }

  @Test
  void answersFalseWhenTheScheduleMovedOnAlready() {
    dynamo.answersUpdates(List.of(CompletableFuture.failedFuture(
        ConditionalCheckFailedException.builder().message("moved").build())));
    ScheduledAutomation due = new ScheduledAutomation(WORKSPACE, BOARD, RULE,
        NOW.plusSeconds(300));

    assertFalse(await(automations.advanceSchedule(due,
        NOW.plusSeconds(600))));
  }

  @Test
  void onlyOneOfTwoAttemptsWinsTheSameDueFire() {
    dynamo.answersUpdates(List.of(
        CompletableFuture.completedFuture(UpdateItemResponse.builder().build()),
        CompletableFuture.failedFuture(ConditionalCheckFailedException
            .builder().message("moved").build())));
    ScheduledAutomation due = new ScheduledAutomation(WORKSPACE, BOARD, RULE,
        NOW.plusSeconds(300));

    assertTrue(await(automations.advanceSchedule(due, NOW.plusSeconds(600))));
    assertFalse(await(automations.advanceSchedule(due, NOW.plusSeconds(600))));
  }

  private static void assertOpenWorkspaceGuard(TransactWriteItem guard) {
    assertEquals(Map.of("pk", text("WS#w-1#CLOSED"), "sk", text("CLOSED")),
        guard.conditionCheck().key());
    assertEquals("board-test", guard.conditionCheck().tableName());
    assertEquals("attribute_not_exists(pk)",
        guard.conditionCheck().conditionExpression());
  }

  private static AttributeValue text(String value) {
    return AttributeValue.builder().s(value).build();
  }

  private static Change<Automation> renamed() {
    Automation changed = rule(SAVED).redefine(new Definition("Nova", true,
        DEFINITION.trigger(), Optional.empty(), DEFINITION.actions()), BY)
        .state();
    return Change.of(changed, Automation
        .create(RULE, BOARD, WORKSPACE, DEFINITION, BY).facts().get(0));
  }

  private Uni<Automation> creating() {
    return automations.create(WORKSPACE,
        Automation.create(RULE, BOARD, WORKSPACE, DEFINITION, BY), CONTEXT);
  }

  private TransactWriteItem lastAction() {
    return dynamo.transaction().transactItems().getLast();
  }

  @Test
  void createsOnlyWhileTheWorkspaceIsOpen() {
    dynamo.acceptsWrites();

    await(creating());

    assertOpenWorkspaceGuard(lastAction());
  }

  @Test
  void savesOnlyWhileTheWorkspaceIsOpen() {
    dynamo.acceptsWrites();

    await(automations.save(WORKSPACE, renamed(), CONTEXT));

    assertOpenWorkspaceGuard(lastAction());
  }

  @Test
  void savesForTheShutdownWithoutTheMarkCondition() {
    dynamo.acceptsWrites();

    await(automations.saveForShutdown(WORKSPACE, renamed(), CONTEXT));

    assertTrue(dynamo.transaction().transactItems().stream()
        .noneMatch(item -> item.conditionCheck() != null));
  }

  @Test
  void refusesTheCreationInADeletedWorkspace() {
    dynamo.refusesWrites(canceled(NONE, NONE, NONE, CONDITION_FAILED));

    BoardError error = assertFails(creating());

    assertEquals(BoardError.Code.WORKSPACE_DELETED, error.code());
  }

  @Test
  void refusesTheChangeInADeletedWorkspace() {
    dynamo.refusesWrites(canceled(NONE, NONE, NONE, CONDITION_FAILED));

    BoardError error = assertFails(
        automations.save(WORKSPACE, renamed(), CONTEXT));

    assertEquals(BoardError.Code.WORKSPACE_DELETED, error.code());
  }

  @Test
  void answersTheRepeatedRequestEvenWithTheWorkspaceDeleted() {
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED, CONDITION_FAILED));
    dynamo.reads(ReceiptItem.of(WORKSPACE, CONTEXT, Outcome.CHANGED,
        row(AutomationItem.class, AutomationItem.of(WORKSPACE, rule(SAVED),
            SAVED)),
        MockedDynamo.NOW.plusSeconds(60)));

    assertEquals(rule(SAVED), await(automations.save(WORKSPACE,
        Change.none(rule(SAVED)), CONTEXT)));
  }

  @Test
  void repeatsTheWriteThatConflictedOnTheMark() {
    when(dynamo.client
        .transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(
            canceled(NONE, NONE, NONE, "TransactionConflict")))
        .thenReturn(CompletableFuture.completedFuture(
            TransactWriteItemsResponse.builder().build()));

    await(creating());

    verify(dynamo.client, times(2))
        .transactWriteItems(any(TransactWriteItemsRequest.class));
  }

  @Test
  void givesUpAfterThreeRepeatsOfAConflictOnTheMark() {
    dynamo.refusesWrites(
        canceled(NONE, NONE, NONE, "TransactionConflict"));

    BoardError error = assertFails(creating());

    assertEquals(BoardError.Code.PRECONDITION_FAILED, error.code());
    verify(dynamo.client, times(4))
        .transactWriteItems(any(TransactWriteItemsRequest.class));
  }

  @Test
  void doesNotRepeatAConflictAwayFromTheMark() {
    dynamo.refusesWrites(
        canceled("TransactionConflict", NONE, NONE, NONE));

    BoardError error = assertFails(creating());

    assertEquals(BoardError.Code.PRECONDITION_FAILED, error.code());
    verify(dynamo.client, times(1))
        .transactWriteItems(any(TransactWriteItemsRequest.class));
  }

  private static Automation scheduled(Instant createdAt) {
    Definition definition = new Definition("Agenda", true,
        new AutomationTrigger.Schedule(Duration.ofMinutes(5),
            new ColumnId("c-doing")),
        Optional.empty(), DEFINITION.actions());
    return new Automation(RULE, BOARD, WORKSPACE, AutomationScope.BOARD,
        definition, createdAt, "p-ana", createdAt, "p-ana", SAVED);
  }
}
