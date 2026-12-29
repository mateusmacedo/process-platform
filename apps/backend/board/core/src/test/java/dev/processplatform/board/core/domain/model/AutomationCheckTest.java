package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.application.service.BindingSamples;
import dev.processplatform.board.core.application.service.FakeExpressionEngine;
import dev.processplatform.board.core.application.service.SimpleFieldsValidator;
import dev.processplatform.board.core.domain.model.Automation.Definition;
import dev.processplatform.board.core.domain.model.AutomationAction.CardSubject;
import dev.processplatform.board.core.domain.model.AutomationAction.ColumnTarget;
import dev.processplatform.board.core.domain.model.AutomationAction.LabelSource;
import dev.processplatform.board.core.domain.model.AutomationAction.PersonSource;

class AutomationCheckTest {

  private static final BoardId BOARD = new BoardId("b-compras");
  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DONE = new ColumnId("c-done");
  private static final BoardBindings BINDINGS = new BoardBindings(List.of(
      BindingSamples.version(BOARD, BindingSamples.REVIEW, 1,
          BindingSamples.terms(TODO))));
  private static final LabelId URGENT = new LabelId("l-urgente");
  private static final Instant NOW = Instant.parse("2026-12-17T10:00:00Z");
  private static final AutomationTrigger MOVED = new AutomationTrigger.Event(
      "card.moved", 1);
  private static final AutomationAction MOVE_TO_TODO = new AutomationAction.MoveCard(
      CardSubject.EVENT_CARD,
      new ColumnTarget.Fixed(TODO));

  private final Board board = new Board(BOARD, WORKSPACE, "Compras",
      CodePrefix.standard(), new BoardRules(Set.of()), Optional.of(DONE),
      new BoardLabels(List.of(new Label(URGENT, "Urgente", Color.DANGER))), 1,
      0, Revision.unsaved());
  private final List<Column> columns = List.of(column(TODO), column(DONE));
  private final List<CardType> types = List.of(new CardType(
      new CardTypeId("t-pedido"), BOARD, "Pedido", Color.SUCCESS,
      new CardFields(List.of(new CardField("paid", "Pago",
          CardFieldKind.BOOLEAN, List.of(), Optional.empty(), false))),
      0, NOW,
      Revision.unsaved()));
  private final List<Automation> others = new ArrayList<>();

  @Test
  void acceptsAValidDefinition() {
    assertTrue(check().refusals(definition("Regra", MOVED, List.of(
        MOVE_TO_TODO)), Optional.empty()).isEmpty());
  }

  @Test
  void refusesABlankOrLongName() {
    assertEquals(List.of("name"), fields(definition("  ", MOVED, List.of(
        MOVE_TO_TODO))));
    assertEquals(List.of("name"), fields(definition("x".repeat(81), MOVED,
        List.of(MOVE_TO_TODO))));
  }

  @Test
  void refusesANameAnotherAutomationOfTheBoardAlreadyUses() {
    others.add(automation("a-1", "Regra"));

    assertEquals(List.of("name"), fields(definition(" regra ", MOVED,
        List.of(MOVE_TO_TODO))));
  }

  @Test
  void acceptsTheNameOfTheAutomationBeingEdited() {
    others.add(automation("a-1", "Regra"));

    assertTrue(check().refusals(definition("Regra", MOVED, List.of(
        MOVE_TO_TODO)), Optional.of(new AutomationId("a-1"))).isEmpty());
  }

  @Test
  void refusesAnUnknownEventAndAScheduleShorterThanAMinute() {
    assertEquals(List.of("trigger"), fields(definition("Regra",
        new AutomationTrigger.Event("card.exploded", 1), List.of(
            MOVE_TO_TODO))));
    assertEquals(List.of("trigger"), fields(definition("Regra",
        schedule(Duration.ofSeconds(30), TODO), List.of(
            MOVE_TO_TODO))));
  }

  @Test
  void refusesAScheduleLongerThanThirtyOneDays() {
    assertEquals(List.of("trigger"), fields(definition("Regra",
        schedule(Duration.ofDays(32), TODO), List.of(MOVE_TO_TODO))));
  }

  @Test
  void refusesAScheduleWhoseSourceColumnIsNotOnTheBoard() {
    assertEquals(List.of("trigger"), fields(definition("Regra",
        schedule(Duration.ofMinutes(5), new ColumnId("c-nenhuma")), List.of(
            MOVE_TO_TODO))));
  }

  @Test
  void acceptsAScheduleOfAMinuteWithAColumnOfTheBoard() {
    assertTrue(check().refusals(definition("Regra",
        schedule(Duration.ofMinutes(1), TODO), List.of(
            MOVE_TO_TODO)),
        Optional.empty()).isEmpty());
  }

  private static AutomationTrigger schedule(Duration interval,
      ColumnId sourceColumn) {
    return new AutomationTrigger.Schedule(interval, sourceColumn);
  }

  @Test
  void refusesAConditionThatDoesNotCompile() {
    assertEquals(List.of("condition"), fields(definition("Regra", MOVED,
        Optional.of("quebrada entrada"), List.of(MOVE_TO_TODO))));
  }

  @Test
  void refusesABlankOrLongCondition() {
    assertEquals(List.of("condition"), fields(definition("Regra", MOVED,
        Optional.of(" "), List.of(MOVE_TO_TODO))));
    assertEquals(List.of("condition"), fields(definition("Regra", MOVED,
        Optional.of("x".repeat(501)), List.of(MOVE_TO_TODO))));
  }

  @Test
  void refusesNoActionsAndMoreThanTheLimit() {
    assertEquals(List.of("actions"), fields(definition("Regra", MOVED,
        List.of())));
    assertEquals(List.of("actions"), fields(definition("Regra", MOVED,
        java.util.Collections.nCopies(11, MOVE_TO_TODO))));
  }

  @Test
  void refusesAFixedColumnThatTheBoardDoesNotHave() {
    assertEquals(List.of("actions[0]"), fields(definition("Regra", MOVED,
        List.of(new AutomationAction.MoveCard(CardSubject.EVENT_CARD,
            new ColumnTarget.Fixed(new ColumnId("c-nenhuma")))))));
  }

  @Test
  void refusesTheDoneColumnWhenTheBoardHasNone() {
    Board semConclusao = new Board(BOARD, WORKSPACE, "Compras",
        CodePrefix.standard(), new BoardRules(Set.of()), Optional.empty(),
        BoardLabels.none(), 1, 0, Revision.unsaved());
    AutomationCheck check = new AutomationCheck(semConclusao, columns, types,
        BINDINGS, others, new FakeExpressionEngine(),
        new SimpleFieldsValidator());

    assertEquals(List.of("actions[0]"), names(check.refusals(definition(
        "Regra", MOVED, List.of(new AutomationAction.MoveCard(
            CardSubject.EVENT_CARD, new ColumnTarget.Done()))),
        Optional.empty())));
  }

  @Test
  void acceptsTheDoneAndTheEventCardColumnTargets() {
    assertTrue(check().refusals(definition("Regra", MOVED, List.of(
        new AutomationAction.MoveCard(CardSubject.PARENT_OF_EVENT_CARD,
            new ColumnTarget.EventCardColumn()),
        new AutomationAction.MoveCard(CardSubject.EVENT_CARD,
            new ColumnTarget.Done()))),
        Optional.empty()).isEmpty());
  }

  @Test
  void refusesAFixedLabelTheBoardDoesNotHaveAndAcceptsTheParentLabels() {
    assertEquals(List.of("actions[0]"), fields(definition("Regra", MOVED,
        List.of(new AutomationAction.AddLabel(CardSubject.EVENT_CARD,
            new LabelSource.Fixed(new LabelId("l-nenhuma")))))));
    assertTrue(check().refusals(definition("Regra", MOVED, List.of(
        new AutomationAction.AddLabel(CardSubject.EVENT_CARD,
            new LabelSource.Fixed(URGENT)),
        new AutomationAction.AddLabel(CardSubject.EVENT_CARD,
            new LabelSource.ParentLabels()))),
        Optional.empty()).isEmpty());
  }

  @Test
  void refusesAFieldNoTypeOfTheBoardDeclares() {
    assertEquals(List.of("actions[0]"), fields(definition("Regra", MOVED,
        List.of(new AutomationAction.SetField(CardSubject.EVENT_CARD,
            "inexistente", "x")))));
    assertEquals(List.of("actions[0]"), fields(definition("Regra", MOVED,
        List.of(new AutomationAction.SetField(CardSubject.EVENT_CARD, " ",
            "x")))));
    assertTrue(check().refusals(definition("Regra", MOVED, List.of(
        new AutomationAction.SetField(CardSubject.EVENT_CARD, "paid", "true"))),
        Optional.empty()).isEmpty());
    assertEquals(List.of("actions[0]"), fields(definition("Regra", MOVED,
        List.of(new AutomationAction.SetField(CardSubject.EVENT_CARD, "paid",
            "sim")))));
  }

  @Test
  void acceptsAssigningToAFixedPersonOrTheParentAssigneeAndReservesProcessStart() {
    assertTrue(check().refusals(definition("Regra", MOVED, List.of(
        new AutomationAction.AssignCard(CardSubject.EVENT_CARD,
            new PersonSource.Fixed(new PersonId("p-ana"))),
        new AutomationAction.AssignCard(CardSubject.EVENT_CARD,
            new PersonSource.ParentAssignee()),
        new AutomationAction.StartProcess(BindingSamples.REVIEW))),
        Optional.empty()).isEmpty());
  }

  @Test
  void requireValidThrowsTheFieldsRefused() {
    AutomationCheck check = check();
    Definition refused = definition("  ", MOVED, List.of());
    BoardError error = assertThrows(BoardError.class,
        () -> check.requireValid(refused, Optional.empty()));

    assertEquals(BoardError.Code.AUTOMATION_INVALID, error.code());
    assertEquals(List.of("name", "actions"), names(error.fields()));
  }

  @Test
  void requireValidAcceptsAValidDefinition() {
    check().requireValid(definition("Regra", MOVED, List.of(MOVE_TO_TODO)),
        Optional.empty());
  }

  @Test
  void refusesAStartProcessWhoseBindingTheBoardDoesNotPublish() {
    assertEquals(List.of("actions[0]"), fields(definition("Regra", MOVED,
        List.of(new AutomationAction.StartProcess(
            new BindingKey("sumiu"))))));
  }

  private AutomationCheck check() {
    return new AutomationCheck(board, columns, types, BINDINGS, others,
        new FakeExpressionEngine(), new SimpleFieldsValidator());
  }

  private List<String> fields(Definition definition) {
    return names(check().refusals(definition, Optional.empty()));
  }

  private static List<String> names(List<BoardError.FieldRefusal> refusals) {
    return refusals.stream().map(BoardError.FieldRefusal::name).toList();
  }

  private static Definition definition(String name, AutomationTrigger trigger,
      List<AutomationAction> actions) {
    return definition(name, trigger, Optional.empty(), actions);
  }

  private static Definition definition(String name, AutomationTrigger trigger,
      Optional<String> condition, List<AutomationAction> actions) {
    return new Definition(name, true, trigger, condition, actions);
  }

  private static Column column(ColumnId id) {
    return new Column(id, BOARD, id.value(), Position.first(), Optional.empty(),
        false, false, 0, Optional.empty(), Revision.unsaved());
  }

  private static Automation automation(String id, String name) {
    return new Automation(new AutomationId(id), BOARD, WORKSPACE,
        AutomationScope.BOARD, definition(name, MOVED, List.of(MOVE_TO_TODO)),
        NOW, "ana", NOW, "ana", new Revision(1));
  }
}
