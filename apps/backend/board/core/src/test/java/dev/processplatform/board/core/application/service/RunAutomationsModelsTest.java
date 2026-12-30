package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DONE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.Archival;
import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.AutomationExecution;
import dev.processplatform.board.core.domain.model.AutomationExecution.ActionOutcome;
import dev.processplatform.board.core.domain.model.AutomationExecution.ActionResult;
import dev.processplatform.board.core.domain.model.AutomationExecution.Status;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.AutomationScope;
import dev.processplatform.board.core.domain.model.AutomationTemplate;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRule;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFact.CardMoved;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.ChainLink;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.ChildCounts;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.Label;
import dev.processplatform.board.core.domain.model.LabelId;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * Os modelos de automação do quadro (ADR 0047) rodados com a condição em CEL de
 * verdade. Substituem as três reações fixas que saíram do código.
 */
class RunAutomationsModelsTest {

  private static final CardId CARD = new CardId("card-e");
  private static final CardId PARENT = new CardId("card-p");
  private static final CardId CHILD = new CardId("card-c");
  private static final CardId SIBLING = new CardId("card-s");
  private static final CardId GRANDPARENT = new CardId("card-g");
  private static final CardId BLOCKER = new CardId("card-b");
  private static final LabelId URGENT = new LabelId("l-urgente");
  private static final LabelId GONE = new LabelId("l-sumiu");
  private static final AutomationId PARENT_RULE = new AutomationId("auto-pai");
  private static final AutomationId GRAND_RULE = new AutomationId("auto-avo");
  private static final AutomationId RULE = new AutomationId("auto-1");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final InMemoryAutomations automations = new InMemoryAutomations(
      purchases.log);
  private final InMemoryAutomationExecutions executions = new InMemoryAutomationExecutions();
  private final ExpressionEngine engine = new CelExpressionEngine(10_000);
  private RunAutomations run;

  @BeforeEach
  void setUp() {
    storeBoard(BoardLabels.none(), Optional.of(DONE));
    run = new RunAutomations(
        new AutomationBoardPorts(purchases.boards, purchases.columns,
            purchases.cardTypes, purchases.bindings),
        purchases.cards,
        new AutomationRulePorts(automations, engine, purchases.validator),
        executions, CLOCK, NoWorkspaceDeleted.check());
  }

  @Test
  void sendsTheParentToTheDoneColumnWhenEveryChildIsThere() {
    storeTemplate(PARENT_RULE, "parentFollowsChildren");
    place(parent(DOING, Map.of(DONE, 2)));
    place(child(CHILD, DONE, 2));
    place(child(SIBLING, DONE, 3));

    List<AutomationExecution> recorded = run(event("e-1", "card.moved", CHILD));

    assertEquals(Status.RAN, recorded.get(0).status());
    assertEquals(ActionOutcome.APPLIED,
        recorded.get(0).actions().get(0).outcome());
    assertEquals(DONE, stored(PARENT).column());
  }

  @Test
  void keepsTheParentWhileAChildIsOutsideTheDoneColumn() {
    storeTemplate(PARENT_RULE, "parentFollowsChildren");
    place(parent(DOING, Map.of(DONE, 1, DOING, 1)));
    place(child(CHILD, DONE, 2));
    place(child(SIBLING, DOING, 3));

    List<AutomationExecution> recorded = run(event("e-2", "card.moved", CHILD));

    assertEquals(AutomationExecution.CONDITION_FALSE,
        recorded.get(0).reason().orElseThrow());
    assertEquals(DOING, stored(PARENT).column());
  }

  @Test
  void keepsTheParentWithoutChildren() {
    storeTemplate(PARENT_RULE, "parentFollowsChildren");
    place(parent(DOING, Map.of()));
    place(child(CHILD, DONE, 2));

    List<AutomationExecution> recorded = run(event("e-3", "card.moved", CHILD));

    assertEquals(Status.SKIPPED, recorded.get(0).status());
    assertEquals(DOING, stored(PARENT).column());
  }

  @Test
  void countsTheParentAsAlreadyDoneWithoutMovingIt() {
    storeTemplate(PARENT_RULE, "parentFollowsChildren");
    place(parent(DONE, Map.of(DONE, 1)));
    place(child(CHILD, DONE, 2));

    List<AutomationExecution> recorded = run(event("e-4", "card.moved", CHILD));

    assertEquals(Status.RAN, recorded.get(0).status());
    assertEquals(ActionOutcome.IGNORED,
        recorded.get(0).actions().get(0).outcome());
    assertEquals(DONE, stored(PARENT).column());
  }

  @Test
  void keepsTheArchivedParent() {
    storeTemplate(PARENT_RULE, "parentFollowsChildren");
    place(archivedParent(DOING, Map.of(DONE, 1)));
    place(child(CHILD, DONE, 2));

    List<AutomationExecution> recorded = run(event("e-5", "card.moved", CHILD));

    assertEquals(ActionOutcome.IGNORED,
        recorded.get(0).actions().get(0).outcome());
    assertEquals(DOING, stored(PARENT).column());
    assertTrue(stored(PARENT).isArchived());
  }

  @Test
  void keepsTheParentWhenTheAutomationIsOff() {
    store(PARENT_RULE, disabled(template("parentFollowsChildren")));
    place(parent(DOING, Map.of(DONE, 1)));
    place(child(CHILD, DONE, 2));

    assertTrue(run(event("e-6", "card.moved", CHILD)).isEmpty());
    assertEquals(DOING, stored(PARENT).column());
  }

  @Test
  void keepsTheParentWhenTheBoardHasNoDoneColumn() {
    storeBoard(BoardLabels.none(), Optional.empty());
    storeTemplate(PARENT_RULE, "parentFollowsChildren");
    place(parent(DOING, Map.of(DONE, 1)));
    place(child(CHILD, DONE, 2));

    List<AutomationExecution> recorded = run(event("e-7", "card.moved", CHILD));

    assertEquals(Status.SKIPPED, recorded.get(0).status());
    assertEquals(DOING, stored(PARENT).column());
  }

  @Test
  void requiresTheWorkspaceAndTheBoardOfTheCommand() {
    RunAutomations.Trigger trigger = event("e-8", "card.moved", CHILD);
    var boardId = Optional.of(ID);
    assertThrows(NullPointerException.class,
        () -> new RunAutomations.Command(null, boardId, trigger));
    assertThrows(NullPointerException.class,
        () -> new RunAutomations.Command(WORKSPACE, Optional.empty(), null));
  }

  @Test
  void parentFollowsArchivedChildrenMovesTheParentWhenTheLastChildIsArchived() {
    storeTemplate(RULE, "parentFollowsArchivedChildren");
    place(parent(DOING, Map.of(DONE, 1)));
    place(child(SIBLING, DONE, 3));
    place(archivedChild(CHILD, TODO, 2));

    List<AutomationExecution> recorded = run(
        event("e-10", "card.archived", CHILD));

    assertEquals(ActionOutcome.APPLIED,
        recorded.get(0).actions().get(0).outcome());
    assertEquals(DONE, stored(PARENT).column());
  }

  @Test
  void movesTheCardToTheDoneColumnWhenTheProcessCompletes() {
    storeTemplate(RULE, "processEndMovesCard");
    place(card(CARD, DOING, 1));

    List<AutomationExecution> recorded = run(
        closed("e-11", CARD, "completed"));

    assertEquals(ActionOutcome.APPLIED,
        recorded.get(0).actions().get(0).outcome());
    assertEquals(DONE, stored(CARD).column());
    assertEquals(new ChainLink(1, RULE.value(), "Fim do processo move o cartão",
        "e-11"), purchases.log.contexts().get(0).chain());
  }

  @Test
  void skipsTheCardWhenTheRunWasCancelled() {
    storeTemplate(RULE, "processEndMovesCard");
    place(card(CARD, DOING, 1));

    List<AutomationExecution> recorded = run(
        closed("e-12", CARD, "cancelled"));

    assertEquals(AutomationExecution.CONDITION_FALSE,
        recorded.get(0).reason().orElseThrow());
    assertEquals(DOING, stored(CARD).column());
  }

  @Test
  void onlyLeavesTheCardWhenTheAutomationIsOff() {
    store(RULE, disabled(template("processEndMovesCard")));
    place(card(CARD, DOING, 1));

    assertTrue(run(closed("e-13", CARD, "completed")).isEmpty());
    assertEquals(DOING, stored(CARD).column());
  }

  @Test
  void refusesTheMoveWhenTheDoneColumnIsLocked() {
    storeTemplate(RULE, "processEndMovesCard");
    storeColumnLocked(DONE);
    place(card(CARD, DOING, 1));

    List<AutomationExecution> recorded = run(
        closed("e-14", CARD, "completed"));

    assertEquals(ActionOutcome.FAILED,
        recorded.get(0).actions().get(0).outcome());
    assertTrue(recorded.get(0).actions().get(0).reason().isPresent());
    assertEquals(DOING, stored(CARD).column());
  }

  @Test
  void leavesTheCardAloneWhenItIsAlreadyInTheDoneColumn() {
    storeTemplate(RULE, "processEndMovesCard");
    place(card(CARD, DONE, 1));

    List<AutomationExecution> recorded = run(
        closed("e-15", CARD, "completed"));

    assertEquals(ActionOutcome.IGNORED,
        recorded.get(0).actions().get(0).outcome());
    assertEquals(DONE, stored(CARD).column());
  }

  @Test
  void assignsTheChildAndItsLabelsFromTheParentWhenItIsCreated() {
    storeBoard(new BoardLabels(List.of(new Label(URGENT, "Urgente",
        Color.DANGER))), Optional.of(DONE));
    storeTemplate(RULE, "childInherits");
    place(parentWith(DOING, List.of(URGENT), Optional.of(FixedGrants.ANA)));
    place(child(CHILD, TODO, 2));
    assertEquals(Optional.empty(), stored(CHILD).assignee());

    List<AutomationExecution> recorded = run(
        event("e-16", "card.created", CHILD));

    assertEquals(List.of(ActionOutcome.APPLIED, ActionOutcome.APPLIED),
        recorded.get(0).actions().stream()
            .map(ActionResult::outcome).toList());
    assertEquals(Optional.of(FixedGrants.ANA), stored(CHILD).assignee());
    assertEquals(List.of(URGENT), stored(CHILD).labels());
  }

  @Test
  void inheritsTheLabelsOfTheParentWhenTheChildComesFromAConversion() {
    storeBoard(new BoardLabels(List.of(new Label(URGENT, "Urgente",
        Color.DANGER))), Optional.of(DONE));
    storeTemplate(RULE, "childInherits");
    place(parentWith(DOING, List.of(URGENT), Optional.empty()));
    place(child(CHILD, TODO, 2));

    run(event("e-17", "card.created", CHILD));

    assertEquals(List.of(URGENT), stored(CHILD).labels());
  }

  @Test
  void inheritsOnlyTheLabelsTheBoardCatalogStillHas() {
    storeBoard(new BoardLabels(List.of(new Label(URGENT, "Urgente",
        Color.DANGER))), Optional.of(DONE));
    storeTemplate(RULE, "childInherits");
    place(
        parentWith(DOING, List.of(URGENT, GONE), Optional.of(FixedGrants.ANA)));
    place(child(CHILD, TODO, 2));

    List<AutomationExecution> recorded = run(
        event("e-18", "card.created", CHILD));

    assertEquals(ActionOutcome.APPLIED,
        recorded.get(0).actions().get(1).outcome());
    assertEquals(List.of(URGENT), stored(CHILD).labels());
    assertEquals(Optional.of(FixedGrants.ANA), stored(CHILD).assignee());
  }

  @Test
  void inheritsNothingWhenTheAutomationIsOff() {
    store(RULE, disabled(template("childInherits")));
    place(parentWith(DOING, List.of(URGENT), Optional.of(FixedGrants.ANA)));
    place(child(CHILD, TODO, 2));

    assertTrue(run(event("e-19", "card.created", CHILD)).isEmpty());
    assertEquals(List.of(), stored(CHILD).labels());
    assertEquals(Optional.empty(), stored(CHILD).assignee());
  }

  @Test
  void leavesTheChildAloneWhenTheParentHasNothingToGive() {
    storeTemplate(RULE, "childInherits");
    place(parent(DOING, Map.of()));
    place(child(CHILD, TODO, 2));

    List<AutomationExecution> recorded = run(
        event("e-20", "card.created", CHILD));

    assertEquals(ActionOutcome.IGNORED,
        recorded.get(0).actions().get(0).outcome());
    assertEquals(Optional.empty(), stored(CHILD).assignee());
  }

  @Test
  void movesTheParentToTheEndOfTheDoneColumnWithTheLastChild() {
    storeTemplate(PARENT_RULE, "parentFollowsChildren");
    place(child(SIBLING, DONE, 3));
    place(parent(DOING, Map.of(DONE, 2)));
    place(child(CHILD, DONE, 2));

    run(event("e-21", "card.moved", CHILD));

    assertTrue(stored(PARENT).position()
        .compareTo(stored(SIBLING).position()) > 0);
  }

  @Test
  void movesAsTheSystemWithTheCauseAndTheCorrelationOfTheEvent() {
    storeTemplate(PARENT_RULE, "parentFollowsChildren");
    place(parent(DOING, Map.of(DONE, 2)));
    place(child(CHILD, DONE, 2));
    place(child(SIBLING, DONE, 3));

    run(event("e-22", "card.moved", CHILD));

    CommandContext context = purchases.log.contexts().get(0);
    assertTrue(context.actor().isSystem());
    assertEquals(new IdempotencyKey("auto:auto-pai:e-22:0"),
        context.idempotencyKey());
    assertEquals("corr-1", context.correlationId());
    assertEquals(new ChainLink(1, PARENT_RULE.value(),
        "Pai acompanha os filhos", "e-22"), context.chain());
    CardMoved fact = (CardMoved) purchases.log.facts().get(0);
    assertEquals("system", fact.occurrence().actor());
    assertEquals(PARENT.value(), fact.occurrence().aggregateId());
    assertEquals(DONE.value(), fact.toColumnId());
  }

  @Test
  void leavesTheParentWhileASiblingIsOutsideTheDoneColumn() {
    storeTemplate(PARENT_RULE, "parentFollowsChildren");
    place(parent(DOING, Map.of(DONE, 1, TODO, 1)));
    place(child(CHILD, DONE, 2));
    place(child(SIBLING, TODO, 3));

    List<AutomationExecution> recorded = run(
        event("e-23", "card.moved", CHILD));

    assertEquals(AutomationExecution.CONDITION_FALSE,
        recorded.get(0).reason().orElseThrow());
    assertEquals(DOING, stored(PARENT).column());
  }

  @Test
  void doesNothingWhenTheEventIsRepeatedAfterTheParentMoved() {
    storeTemplate(PARENT_RULE, "parentFollowsChildren");
    place(parent(DOING, Map.of(DONE, 2)));
    place(child(CHILD, DONE, 2));
    place(child(SIBLING, DONE, 3));
    run(event("e-24", "card.moved", CHILD));

    assertTrue(run(event("e-24", "card.moved", CHILD)).isEmpty());
    assertEquals(1, purchases.log.facts().stream()
        .filter(CardMoved.class::isInstance).count());
  }

  @Test
  void doesNothingWhenTheAutomationIsOffForTheChildInTheDoneColumn() {
    store(PARENT_RULE, disabled(template("parentFollowsChildren")));
    place(parent(DOING, Map.of(DONE, 1)));
    place(child(CHILD, DONE, 2));

    assertTrue(run(event("e-25", "card.moved", CHILD)).isEmpty());
    assertEquals(DOING, stored(PARENT).column());
  }

  @Test
  void doesNothingForTheChildThatIsGoneOrHasNoParent() {
    storeTemplate(PARENT_RULE, "parentFollowsChildren");
    place(card(CHILD, DONE, 2));

    assertEquals(Status.SKIPPED,
        run(event("e-26", "card.moved", CHILD)).get(0).status());
    assertEquals(Status.SKIPPED,
        run(event("e-27", "card.moved", new CardId("card-x"))).get(0).status());
    assertEquals(0, purchases.log.facts().stream()
        .filter(CardMoved.class::isInstance).count());
  }

  @Test
  void doesNothingWhenTheParentOrItsBoardIsGone() {
    storeTemplate(PARENT_RULE, "parentFollowsChildren");
    place(child(CHILD, DONE, 2));

    assertEquals(Status.SKIPPED,
        run(event("e-28", "card.moved", CHILD)).get(0).status());

    purchases.boards.clear();
    assertTrue(run(event("e-29", "card.moved", CHILD)).isEmpty());
  }

  @Test
  void endsRefusedWhenABlockerHoldsTheParent() {
    storeBoard(BoardLabels.none(), Optional.of(DONE),
        BoardRule.DONE_WAITS_BLOCKERS);
    storeTemplate(PARENT_RULE, "parentFollowsChildren");
    place(card(BLOCKER, TODO, 4));
    place(parentBlockedBy(DOING, BLOCKER, Map.of(DONE, 1)));
    place(child(CHILD, DONE, 2));

    List<AutomationExecution> recorded = run(
        event("e-30", "card.moved", CHILD));

    assertEquals(ActionOutcome.FAILED,
        recorded.get(0).actions().get(0).outcome());
    assertTrue(recorded.get(0).actions().get(0).reason().isPresent());
    assertEquals(DOING, stored(PARENT).column());
  }

  @Test
  void endsRefusedWhenTheDoneColumnOfTheParentIsLocked() {
    storeTemplate(PARENT_RULE, "parentFollowsChildren");
    storeColumnLocked(DONE);
    place(parent(DOING, Map.of(DONE, 1)));
    place(child(CHILD, DONE, 2));

    List<AutomationExecution> recorded = run(
        event("e-31", "card.moved", CHILD));

    assertEquals(ActionOutcome.FAILED,
        recorded.get(0).actions().get(0).outcome());
    assertEquals(DOING, stored(PARENT).column());
  }

  @Test
  void failsAfterTheAttemptsWhenEveryAttemptIsDisputed() {
    storeTemplate(PARENT_RULE, "parentFollowsChildren");
    place(parent(DOING, Map.of(DONE, 1)));
    place(child(CHILD, DONE, 2));
    purchases.cards.interfereWithMoves(() -> purchases.touchColumn(DOING));

    List<AutomationExecution> recorded = run(
        event("e-32", "card.moved", CHILD));

    assertEquals(ActionOutcome.FAILED,
        recorded.get(0).actions().get(0).outcome());
    assertEquals(DOING, stored(PARENT).column());
  }

  @Test
  void requiresEveryPartOfTheTrigger() {
    assertThrows(NullPointerException.class,
        () -> new RunAutomations.Trigger(null, "card.moved", 1, "corr-1", 0,
            Optional.empty(), Optional.empty()));
    assertThrows(NullPointerException.class,
        () -> new RunAutomations.Trigger("e-33", null, 1, "corr-1", 0,
            Optional.empty(), Optional.empty()));
    assertThrows(NullPointerException.class,
        () -> new RunAutomations.Trigger("e-33", "card.moved", 1, null, 0,
            Optional.empty(), Optional.empty()));
  }

  @Test
  void stopsTheClimbWithOneAutomation() {
    storeTemplate(PARENT_RULE, "parentFollowsChildren");
    place(grandparent(TODO, Map.of(DONE, 1)));
    place(parentWithParent(DONE, Map.of(DONE, 1)));

    List<AutomationExecution> recorded = run(
        movedWithAutomation("e-34", PARENT, PARENT_RULE));

    assertEquals(AutomationExecution.SELF_TRIGGERED,
        recorded.get(0).reason().orElseThrow());
    assertEquals(TODO, stored(GRANDPARENT).column());
  }

  @Test
  void climbsTheHierarchyWithASecondAutomation() {
    storeTemplate(PARENT_RULE, "parentFollowsChildren");
    storeTemplate(GRAND_RULE, "parentFollowsChildren");
    place(grandparent(TODO, Map.of(DONE, 1)));
    place(parentWithParent(DONE, Map.of(DONE, 1)));

    List<AutomationExecution> recorded = run(
        movedWithAutomation("e-35", PARENT, PARENT_RULE));

    assertEquals(Status.RAN, recorded.stream()
        .filter(execution -> execution.automation().equals(GRAND_RULE))
        .findFirst().orElseThrow().status());
    assertEquals(DONE, stored(GRANDPARENT).column());
  }

  private RunAutomations.Trigger event(String eventId, String type,
      CardId card) {
    return new RunAutomations.Trigger(eventId, type, 1, "corr-1", 0,
        Optional.empty(), Optional.of(card), Optional.empty());
  }

  private RunAutomations.Trigger closed(String eventId, CardId card,
      String cause) {
    return new RunAutomations.Trigger(eventId, "run.closed", 1, "corr-1", 0,
        Optional.empty(), Optional.of(card), Optional.of(cause));
  }

  private RunAutomations.Trigger movedWithAutomation(String eventId,
      CardId card, AutomationId automation) {
    return new RunAutomations.Trigger(eventId, "card.moved", 1, "corr-1", 1,
        Optional.of(automation.value()), Optional.of(card), Optional.empty());
  }

  private List<AutomationExecution> run(RunAutomations.Trigger trigger) {
    return await(run.execute(new RunAutomations.Command(WORKSPACE,
        Optional.of(ID), trigger)));
  }

  private void storeBoard(BoardLabels labels, Optional<ColumnId> done,
      BoardRule... rules) {
    purchases.boards.put(new Board(ID, WORKSPACE, "Compras",
        CodePrefix.standard(), new BoardRules(Set.of(rules)), done, labels, 1,
        0, SAVED));
  }

  private void storeColumnLocked(ColumnId id) {
    Column current = purchases.columns.get(WORKSPACE, id);
    purchases.storeColumn(id, current.wip(), current.hidden(), true,
        current.occupancy());
  }

  private void storeTemplate(AutomationId id, String key) {
    store(id, template(key));
  }

  private void store(AutomationId id, Automation.Definition definition) {
    automations.put(WORKSPACE, new Automation(id, ID, WORKSPACE,
        AutomationScope.BOARD, definition, CLOCK.instant(), "ana",
        CLOCK.instant(), "ana", Revision.unsaved()));
  }

  private static Automation.Definition template(String key) {
    return AutomationTemplate.find(key).orElseThrow().definition();
  }

  private static Automation.Definition disabled(
      Automation.Definition definition) {
    return new Automation.Definition(definition.name(), false,
        definition.trigger(), definition.condition(), definition.actions());
  }

  private Card stored(CardId id) {
    return await(purchases.cards.find(WORKSPACE, id));
  }

  /** Grava o cartão e soma uma ocupação na coluna, como o quadro faz. */
  private void place(Card card) {
    purchases.cards.put(WORKSPACE, card);
    Column current = purchases.columns.get(WORKSPACE, card.column());
    purchases.columns.put(WORKSPACE, new Column(current.id(), current.board(),
        current.name(), current.position(), current.wip(), current.hidden(),
        current.locked(), current.occupancy() + 1,
        Optional.of(card.position()), current.revision()));
  }

  private static Card card(CardId id, ColumnId column, long number) {
    return cardWith(id, column, number, Optional.empty(), List.of(),
        Optional.empty(), ChildCounts.none(), Optional.empty());
  }

  private static Card parent(ColumnId column, Map<ColumnId, Integer> children) {
    return cardWith(PARENT, column, 1, Optional.empty(), List.of(),
        Optional.empty(), new ChildCounts(children), Optional.empty());
  }

  private static Card archivedParent(ColumnId column,
      Map<ColumnId, Integer> children) {
    return cardWith(PARENT, column, 1, Optional.empty(), List.of(),
        Optional.empty(), new ChildCounts(children),
        Optional.of(new Archival(CLOCK.instant(), PARENT)));
  }

  private static Card parentWith(ColumnId column, List<LabelId> labels,
      Optional<PersonId> assignee) {
    return cardWith(PARENT, column, 1, Optional.empty(), labels, assignee,
        ChildCounts.none(), Optional.empty());
  }

  private static Card parentBlockedBy(ColumnId column, CardId blocker,
      Map<ColumnId, Integer> children) {
    return cardWith(PARENT, column, 1, Optional.empty(), List.of(),
        Optional.empty(), new ChildCounts(children), Optional.empty(),
        List.of(blocker));
  }

  private static Card parentWithParent(ColumnId column,
      Map<ColumnId, Integer> children) {
    return cardWith(PARENT, column, 1, Optional.of(GRANDPARENT), List.of(),
        Optional.empty(), new ChildCounts(children), Optional.empty());
  }

  private static Card grandparent(ColumnId column,
      Map<ColumnId, Integer> children) {
    return cardWith(GRANDPARENT, column, 3, Optional.empty(), List.of(),
        Optional.empty(), new ChildCounts(children), Optional.empty());
  }

  private static Card child(CardId id, ColumnId column, long number) {
    return cardWith(id, column, number, Optional.of(PARENT), List.of(),
        Optional.empty(), ChildCounts.none(), Optional.empty());
  }

  private static Card archivedChild(CardId id, ColumnId column, long number) {
    return cardWith(id, column, number, Optional.of(PARENT), List.of(),
        Optional.empty(), ChildCounts.none(),
        Optional.of(new Archival(CLOCK.instant(), id)));
  }

  private static Card cardWith(CardId id, ColumnId column, long number,
      Optional<CardId> parent, List<LabelId> labels,
      Optional<PersonId> assignee, ChildCounts children,
      Optional<Archival> archival) {
    return cardWith(id, column, number, parent, labels, assignee, children,
        archival, List.of());
  }

  private static Card cardWith(CardId id, ColumnId column, long number,
      Optional<CardId> parent, List<LabelId> labels,
      Optional<PersonId> assignee, ChildCounts children,
      Optional<Archival> archival, List<CardId> blockers) {
    return new Card(id, ID, column, number, Position.first(),
        "Cartão " + id.value(), "", Optional.empty(), CardFieldValues.none(),
        labels, Optional.empty(), Checklist.none(), assignee, parent, blockers,
        List.of(), children, 0, archival, SAVED);
  }
}
