package dev.playground.board.core.application.service;

import static dev.playground.board.core.application.service.PurchasesBoard.ID;
import static dev.playground.board.core.application.service.PurchasesBoard.TODO;
import static dev.playground.board.core.application.service.PurchasesBoard.DOING;
import static dev.playground.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.playground.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.playground.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.board.core.domain.model.IdempotencyKey;

import dev.playground.board.core.domain.model.Actor;
import dev.playground.board.core.domain.model.Authorship;
import dev.playground.board.core.domain.model.Automation;
import dev.playground.board.core.domain.model.AutomationScope;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.AutomationAction;
import dev.playground.board.core.domain.model.AutomationAction.ColumnTarget;
import dev.playground.board.core.domain.model.AutomationAction.CardSubject;
import dev.playground.board.core.domain.model.AutomationExecution;
import dev.playground.board.core.domain.model.AutomationExecution.ActionOutcome;
import dev.playground.board.core.domain.model.AutomationExecution.Status;
import dev.playground.board.core.domain.model.AutomationId;
import dev.playground.board.core.domain.model.AutomationTrigger;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.WorkspaceMember;
import dev.playground.board.core.domain.model.Position;
import dev.playground.board.core.domain.model.PersonId;
import dev.playground.board.core.domain.model.BoardBindingVersion;
import dev.playground.board.core.domain.model.BindingKey;
import dev.playground.board.core.domain.model.ChainLink;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.CardFact.RunStartRequested;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RunAutomationsTest {

  private static final CardId EVENT_CARD = new CardId("card-e");
  private static final AutomationId AUTOMATION = new AutomationId("auto-1");
  private static final BoardBindingVersion REVIEW = BindingSamples.version(ID,
      BindingSamples.REVIEW, 2, BindingSamples.terms(DOING));
  private static final AutomationId OTHER = new AutomationId(
      "auto-2");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final InMemoryAutomations automations = new InMemoryAutomations(
      purchases.log);
  private final InMemoryAutomationExecutions executions = new InMemoryAutomationExecutions();
  private final FakeExpressionEngine engine = new FakeExpressionEngine();
  private RunAutomations run;

  @BeforeEach
  void setUp() {
    purchases.cards.put(WORKSPACE, PurchasesBoard.card(EVENT_CARD, TODO, 1,
        Position.first(), "Caixas"));
    Column todo = purchases.columns.get(WORKSPACE, TODO);
    purchases.columns.put(WORKSPACE, new Column(todo.id(), todo.board(),
        todo.name(), todo.position(), todo.wip(), todo.hidden(), todo.locked(),
        todo.occupancy() + 1, Optional.of(Position.first()), todo.revision()));
    purchases.bindings.put(WORKSPACE, REVIEW);
    run = new RunAutomations(
        new AutomationBoardPorts(purchases.boards, purchases.columns,
            purchases.cardTypes, purchases.bindings),
        purchases.cards,
        new AutomationRulePorts(automations, engine, purchases.validator),
        executions, CLOCK);
  }

  @Test
  void movesTheEventCardAndRecordsTheRun() {
    store(AUTOMATION, Optional.empty(), List.of(moveTo(DOING)));

    List<AutomationExecution> recorded = run(
        trigger("e-1", 0, Optional.empty()));

    assertEquals(Status.RAN, recorded.get(0).status());
    assertEquals(ActionOutcome.APPLIED,
        recorded.get(0).actions().get(0).outcome());
    assertEquals(DOING, eventCard().column());
  }

  @Test
  void aRedeliveredEventRunsNothingAgain() {
    store(AUTOMATION, Optional.empty(), List.of(moveTo(DOING)));
    run(trigger("e-1", 0, Optional.empty()));

    List<AutomationExecution> again = run(trigger("e-1", 0, Optional.empty()));

    assertTrue(again.isEmpty());
    assertEquals(1, executions.size());
  }

  @Test
  void neverReactsToItsOwnEffect() {
    store(AUTOMATION, Optional.empty(), List.of(moveTo(DOING)));

    List<AutomationExecution> recorded = run(trigger("e-2", 1,
        Optional.of(AUTOMATION.value())));

    assertEquals(AutomationExecution.SELF_TRIGGERED,
        recorded.get(0).reason().orElseThrow());
    assertEquals(TODO, eventCard().column());
  }

  @Test
  void cutsTheChainAtTheLimitBeforeTheCondition() {
    store(AUTOMATION, Optional.of("quebrada"), List.of(moveTo(DOING)));

    List<AutomationExecution> recorded = run(trigger("e-3", 5,
        Optional.of(OTHER.value())));

    assertEquals(AutomationExecution.CHAIN_LIMIT,
        recorded.get(0).reason().orElseThrow());
    assertEquals(TODO, eventCard().column());
  }

  @Test
  void aFalseConditionIsSkippedWithItsReason() {
    store(AUTOMATION, Optional.of("falso"), List.of(moveTo(DOING)));

    List<AutomationExecution> recorded = run(
        trigger("e-4", 0, Optional.empty()));

    assertEquals(Status.SKIPPED, recorded.get(0).status());
    assertEquals(AutomationExecution.CONDITION_FALSE,
        recorded.get(0).reason().orElseThrow());
  }

  @Test
  void aConditionThatCannotBeComputedFailsWithItsMessage() {
    store(AUTOMATION, Optional.of("desconhecida"), List.of(moveTo(DOING)));

    List<AutomationExecution> recorded = run(
        trigger("e-5", 0, Optional.empty()));

    assertEquals(Status.FAILED, recorded.get(0).status());
    assertEquals("não calculado no teste",
        recorded.get(0).detail().orElseThrow());
  }

  @Test
  void aConditionThatIsNotBooleanFails() {
    store(AUTOMATION, Optional.of("texto"), List.of(moveTo(DOING)));

    List<AutomationExecution> recorded = run(
        trigger("e-6", 0, Optional.empty()));

    assertEquals(Status.FAILED, recorded.get(0).status());
  }

  @Test
  void assignsTheCardWithoutAskingTheAccess() {
    store(AUTOMATION, Optional.empty(), List.of(new AutomationAction.AssignCard(
        CardSubject.EVENT_CARD,
        new AutomationAction.PersonSource.Fixed(FixedGrants.ANA))));

    List<AutomationExecution> recorded = run(
        trigger("e-11", 0, Optional.empty()));

    assertEquals(ActionOutcome.APPLIED,
        recorded.get(0).actions().get(0).outcome());
    assertEquals(Optional.of(FixedGrants.ANA), eventCard().assignee());
  }

  @Test
  void anAssignmentToTheSameResponsibleIsIgnored() {
    store(AUTOMATION, Optional.empty(), List.of(new AutomationAction.AssignCard(
        CardSubject.EVENT_CARD,
        new AutomationAction.PersonSource.Fixed(FixedGrants.ANA))));
    run(trigger("e-12", 0, Optional.empty()));

    List<AutomationExecution> again = run(trigger("e-13", 0, Optional.empty()));

    assertEquals(ActionOutcome.IGNORED,
        again.get(0).actions().get(0).outcome());
  }

  @Test
  void aDisabledAutomationDoesNotRun() {
    store(AUTOMATION, Optional.empty(), List.of(moveTo(DOING)), false);

    assertTrue(run(trigger("e-7", 0, Optional.empty())).isEmpty());
    assertEquals(TODO, eventCard().column());
  }

  @Test
  void anActionThatCannotRunIsAResultNotAnException() {
    store(AUTOMATION, Optional.empty(), List.of(
        new AutomationAction.SetField(CardSubject.EVENT_CARD, "inexistente",
            "x")));

    List<AutomationExecution> recorded = run(
        trigger("e-8", 0, Optional.empty()));

    assertEquals(ActionOutcome.FAILED,
        recorded.get(0).actions().get(0).outcome());
    assertTrue(recorded.get(0).actions().get(0).reason().isPresent());
  }

  void startsTheProcessOnceAndRecordsTheRunWithTheChainOfTheEvent() {
    store(AUTOMATION, Optional.empty(), List.of(startReview()));
    List<AutomationExecution> recorded = run(
        trigger("e-9", 0, Optional.empty()));
    assertEquals(ActionOutcome.APPLIED,
        recorded.get(0).actions().get(0).outcome());
    assertTrue(eventCard().run().isPresent());
    assertEquals(1, runStarts());
    List<CommandContext> contexts = purchases.log.contexts();
    assertEquals(new ChainLink(1, AUTOMATION.value(), "Reação", "e-9"),
        contexts.get(contexts.size() - 1).chain());
    assertTrue(run(trigger("e-9", 0, Optional.empty())).isEmpty());
    assertEquals(1, runStarts());
  }

  @Test
  void skipsAStartWhenTheCardAlreadyHasAnActiveRun() {
    store(AUTOMATION, Optional.empty(), List.of(startReview()));
    run(trigger("e-a", 0, Optional.empty()));
    List<AutomationExecution> recorded = run(
        trigger("e-b", 0, Optional.empty()));
    assertEquals(ActionOutcome.SKIPPED,
        recorded.get(0).actions().get(0).outcome());
    assertEquals(1, runStarts());
  }

  @Test
  void failsAStartWhoseBindingWasRemovedAfterSaving() {
    store(AUTOMATION, Optional.empty(), List.of(
        new AutomationAction.StartProcess(new BindingKey("sumiu"))));
    List<AutomationExecution> recorded = run(
        trigger("e-c", 0, Optional.empty()));
    assertEquals(ActionOutcome.FAILED,
        recorded.get(0).actions().get(0).outcome());
    assertTrue(recorded.get(0).actions().get(0).reason().orElseThrow()
        .contains("O quadro não tem o vínculo sumiu"));
    assertEquals(0, runStarts());
  }

  @Test
  void keepsAKeyUpToTheLimitAndHashesALongerOne() {
    String limit = "k".repeat(IdempotencyKey.MAX_LENGTH);
    String longer = "k".repeat(IdempotencyKey.MAX_LENGTH + 1);
    assertEquals(limit, RunAutomations.boundedKey(limit));
    String hashed = RunAutomations.boundedKey(longer);
    assertTrue(hashed.startsWith("sha256-"));
    assertEquals(71, hashed.length());
    assertEquals(hashed, RunAutomations.boundedKey(longer));
    assertNotEquals(hashed,
        RunAutomations.boundedKey("k".repeat(IdempotencyKey.MAX_LENGTH + 2)));
  }

  private static AutomationAction startReview() {
    return new AutomationAction.StartProcess(BindingSamples.REVIEW);
  }

  private int runStarts() {
    return (int) purchases.log.facts().stream()
        .filter(RunStartRequested.class::isInstance).count();
  }

  @Test
  void runsAPersonEventAtTheLimitOnlyWhenBelowIt() {
    store(AUTOMATION, Optional.empty(), List.of(moveTo(DOING)));

    List<AutomationExecution> recorded = run(trigger("e-10", 4,
        Optional.of(OTHER.value())));

    assertEquals(Status.RAN, recorded.get(0).status());
  }

  @Test
  void theDelegatedCardIsNotFoundWithoutADelegation() {
    assertEquals(Optional.empty(), await(run.delegatedCard(WORKSPACE,
        new dev.playground.board.core.domain.model.TaskId("task-x"))));
  }

  private List<AutomationExecution> run(RunAutomations.Trigger trigger) {
    return await(run.execute(new RunAutomations.Command(WORKSPACE,
        Optional.of(ID), trigger)));
  }

  private static RunAutomations.Trigger trigger(String eventId, int depth,
      Optional<String> automation) {
    return new RunAutomations.Trigger(eventId, "card.moved", 1, "corr-1",
        depth, automation, Optional.of(EVENT_CARD));
  }

  private void store(AutomationId id, Optional<String> condition,
      List<AutomationAction> actions) {
    store(id, condition, actions, true);
  }

  private void store(AutomationId id, Optional<String> condition,
      List<AutomationAction> actions, boolean enabled) {
    Automation.Definition definition = new Automation.Definition("Reação",
        enabled, new AutomationTrigger.Event("card.moved", 1), condition,
        actions);
    Automation automation = new Automation(id, ID, WORKSPACE,
        dev.playground.board.core.domain.model.AutomationScope.BOARD,
        definition,
        CLOCK.instant(), "ana", CLOCK.instant(), "ana",
        dev.playground.board.core.domain.model.Revision.unsaved());
    automations.put(WORKSPACE, automation);
  }

  private static AutomationAction moveTo(ColumnId column) {
    return new AutomationAction.MoveCard(CardSubject.EVENT_CARD,
        new ColumnTarget.Fixed(column));
  }

  private Card eventCard() {
    return await(purchases.cards.find(WORKSPACE, EVENT_CARD));
  }

  @Test
  void aTrueConditionRunsTheActions() {
    store(AUTOMATION, Optional.of("verdadeiro"), List.of(moveTo(DOING)));

    List<AutomationExecution> recorded = run(
        trigger("e-14", 0, Optional.empty()));

    assertEquals(Status.RAN, recorded.get(0).status());
    assertEquals(DOING, eventCard().column());
  }

  @Test
  void runsNothingWhenTheBoardIsUnknown() {
    store(AUTOMATION, Optional.empty(), List.of(moveTo(DOING)));

    assertTrue(await(run.execute(new RunAutomations.Command(WORKSPACE,
        Optional.of(new BoardId("b-x")), trigger("e-15", 0, Optional.empty()))))
        .isEmpty());
  }

  @Test
  void runsNothingWithoutABoardOrACardToTakeItFrom() {
    store(AUTOMATION, Optional.empty(), List.of(moveTo(DOING)));

    assertTrue(await(run.execute(new RunAutomations.Command(WORKSPACE,
        Optional.empty(), new RunAutomations.Trigger("e-16", "card.moved", 1,
            "corr-1", 0, Optional.empty(), Optional.empty()))))
        .isEmpty());
  }

  @Test
  void anotherVersionOfTheEventDoesNotTriggerTheAutomation() {
    store(AUTOMATION, Optional.empty(), List.of(moveTo(DOING)));

    assertTrue(await(run.execute(new RunAutomations.Command(WORKSPACE,
        Optional.of(ID), new RunAutomations.Trigger("e-17", "card.moved", 2,
            "corr-1", 0, Optional.empty(), Optional.of(EVENT_CARD)))))
        .isEmpty());
  }

  @Test
  void aScheduledAutomationIsNotRunByAnEvent() {
    automations.put(WORKSPACE, new Automation(AUTOMATION, ID, WORKSPACE,
        AutomationScope.BOARD, new Automation.Definition("Agenda", true,
            new AutomationTrigger.Schedule(java.time.Duration.ofMinutes(5),
                new ColumnId("c-doing")),
            Optional.empty(), List.of(moveTo(DOING))),
        CLOCK.instant(), "ana",
        CLOCK.instant(), "ana", Revision.unsaved()));

    assertTrue(run(trigger("e-18", 0, Optional.empty())).isEmpty());
  }
}
