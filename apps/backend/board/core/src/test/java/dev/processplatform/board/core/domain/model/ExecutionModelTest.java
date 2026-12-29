package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.CardFact.MilestoneApplied;
import dev.processplatform.board.core.domain.model.CardFact.MilestoneRefused;

class ExecutionModelTest {

  private static final BoardId BOARD = new BoardId("b-1");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final ColumnId DONE = new ColumnId("c-done");
  private static final Instant AT = Instant.parse("2026-12-05T12:00:00Z");
  private static final Authorship BY = new Authorship(new WorkspaceId("w-1"),
      Actor.system(), AT);
  private static final TaskId TASK = new TaskId("run-1.token-3");
  private static final Occurrence OCCURRENCE = BY.occurrence("card-1");
  private static final RunId RUN = new RunId("run-1");
  private static final CardId OWNER = new CardId("owner-1");
  private static final WorkspaceGrants NO_GRANTS = new WorkspaceGrants(
      new WorkspaceId("w-1"), new PersonId("p-ana"), Set.of());

  private static Card card(ColumnId column) {
    return new Card(new CardId("card-1"), BOARD, column, 1, Position.first(),
        "Contrato", "", Optional.empty(), CardFieldValues.none(), List.of(),
        Optional.empty(), Checklist.none(), Optional.empty(), Optional.empty(),
        0, new Revision(1));
  }

  private static Column column(ColumnId id, Optional<WipLimit> wip,
      boolean locked, int occupancy) {
    return new Column(id, BOARD, "Coluna", Position.first(), wip, false,
        locked, occupancy, Optional.empty(), new Revision(1));
  }

  private static BindingTerms terms(ManualColumnChanges manual,
      List<ColumnId> guarded) {
    return new BindingTerms(
        new BindingTrigger.ByColumn(TODO, CardTypeMatch.any()),
        new ProcessVersionRef("proc-1", 1),
        List.of(new MilestoneColumn("Aprovado", DONE)), guarded, manual);
  }

  private static BoardBindingVersion version(BindingTerms terms) {
    return new BoardBindingVersion(BOARD, new BindingKey("review"), 1, terms,
        "p-ana", AT);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "com espaço", "acentuação"})
  void refusesAMalformedTaskId(String value) {
    BoardError error = assertThrows(BoardError.class,
        () -> new TaskId(value));

    assertEquals(BoardError.Code.INVALID_INPUT, error.code());
  }

  @Test
  void refusesAMissingOrTooLongTaskId() {
    String longest = "t".repeat(TaskId.MAX_LENGTH);

    assertEquals(longest, new TaskId(longest).value());
    assertThrows(BoardError.class, () -> new TaskId(longest + "t"));
    assertThrows(BoardError.class, () -> new TaskId(null));
  }

  @Test
  void readsTheValuesThatTheMessagesCarry() {
    assertEquals(Optional.of(TaskState.BLOCKED), TaskState.of("blocked"));
    assertEquals(Optional.of(TaskState.EXPIRED), TaskState.of("expired"));
    assertEquals(Optional.empty(), TaskState.of("lost"));
    assertEquals(Optional.of(RunCause.CANCELLED), RunCause.of("cancelled"));
    assertEquals(Optional.empty(), RunCause.of("ended"));
    assertEquals(Optional.of(TaskAction.RAISE), TaskAction.of("raise"));
    assertEquals(Optional.empty(), TaskAction.of("skip"));
    assertEquals("choose", TaskAction.CHOOSE.value());
    assertTrue(TaskAction.COMPLETE.finishesWork());
    assertFalse(TaskAction.RAISE.finishesWork());
  }

  @Test
  void keepsAStepWithoutNameAsEmptyText() {
    ProcessTask task = new ProcessTask(TASK, new RunId("run-1"),
        new CardId("card-1"), null, TaskState.OPEN);

    assertEquals("", task.stepName());
    assertEquals(CardDelegating.UNNAMED_STEP, CardDelegating.titleOf(task));
  }

  @Test
  void cutsTheNameOfALongStepToTheTitleLimit() {
    ProcessTask task = new ProcessTask(TASK, new RunId("run-1"),
        new CardId("card-1"), "x".repeat(Card.TITLE_MAX_LENGTH + 5),
        TaskState.OPEN);

    assertEquals(Card.TITLE_MAX_LENGTH,
        CardDelegating.titleOf(task).length());
  }

  @Test
  void letsTheTaskGoWhenNoLiveChildHoldsIt() {
    assertFalse(CardDelegating.holds(null, TASK));
    assertFalse(CardDelegating.holds(card(TODO), TASK));
    assertDoesNotThrow(() -> CardDelegating.requireFree(TASK, card(TODO)));
  }

  @Test
  void undoesTheDelegationWhenTheChildIsArchived() {
    Card child = card(TODO).withDelegation(Optional.of(new StepDelegation(
        TASK, new CardId("card-0"), new RunId("run-1"))));

    Card archived = CardArchiving.archiveWith(child, child, BY).state();

    assertTrue(child.delegation().orElseThrow().holds(TASK));
    assertEquals(Optional.empty(), archived.delegation());
  }

  @Test
  void refusesTheFactsOfAMilestoneWithTheWrongResult() {
    assertThrows(IllegalArgumentException.class,
        () -> new MilestoneApplied(OCCURRENCE, "run-1", "card-1", "Aprovado",
            "refused", "c-done"));
    assertThrows(IllegalArgumentException.class,
        () -> new MilestoneRefused(OCCURRENCE, "run-1", "card-1", "Aprovado",
            "applied", "c-done", "column_locked"));
  }

  @Test
  void findsTheColumnsThatABindingCites() {
    BindingTerms terms = terms(ManualColumnChanges.ALLOWED, List.of(DOING));

    assertEquals(Optional.of(DONE), terms.columnOf("Aprovado"));
    assertEquals(Optional.empty(), terms.columnOf("Pago"));
    assertTrue(terms.references(TODO));
    assertTrue(terms.references(DOING));
    assertTrue(terms.references(DONE));
    assertFalse(terms.references(new ColumnId("c-other")));
  }

  @Test
  void admitsTheMilestoneCardAboveTheLimitButNotIntoALockedColumn() {
    Column full = column(DOING, Optional.of(new WipLimit(1, true)), false, 1);

    Column.Admission admission = full.admitBeyondLimit();

    assertTrue(admission.overLimit());
    assertEquals(2, admission.column().occupancy());
    assertFalse(column(DOING, Optional.empty(), false, 0).admitBeyondLimit()
        .overLimit());
    Column locked = column(DOING, Optional.empty(), true, 0);
    assertThrows(BoardError.class, locked::admitBeyondLimit);
  }

  @Test
  void leavesTheCardWithoutRunAsItIs() {
    Card free = card(TODO);

    assertTrue(CardRunning.release(free, new RunId("run-1"),
        RunCause.COMPLETED, BY).isEmpty());
    assertFalse(CardMilestones.heldBy(free, new RunId("run-1")));
  }

  @Test
  void letsTheGuardPassAMoveWithoutTheTargetColumnRead() {
    Card read = card(TODO);
    Card moved = read.placedAt(DOING, Position.first());
    CardMove move = new CardMove(Change.of(moved, new CardFact.CardRetitled(
        OCCURRENCE, "Contrato")), List.of(), List.of());

    assertDoesNotThrow(() -> ColumnGuard.outsideRun(new BoardBindings(List.of(
        version(terms(ManualColumnChanges.ALLOWED, List.of(DOING))))))
        .requireEntry(read, move));
    assertDoesNotThrow(() -> ColumnGuard.duringRun(Optional.of(version(
        terms(ManualColumnChanges.ALLOWED, List.of(DOING)))))
        .requireEntry(read, move));
  }

  @Test
  void letsTheGuardPassAMoveThatDoesNotChangeAnything() {
    Card read = card(TODO);

    assertDoesNotThrow(() -> ColumnGuard.duringRun(Optional.of(
        version(terms(ManualColumnChanges.BLOCKED, List.of()))))
        .requireEntry(read, CardMove.unmoved(read)));
  }

  @Test
  void offersNoActionsOutsideTheGuardedColumnRefusal() {
    assertEquals(List.of(),
        BoardError.cardHasActiveRun("Em execução").allowedActions());
    assertEquals(List.of("start_run"), BoardError
        .cardGuardedColumn("Protegida", List.of("start_run")).allowedActions());
  }

  @Test
  void letsAColumnGoWhenNoBindingIsInUse() {
    assertDoesNotThrow(() -> BoardBindings.none()
        .requireUnused(column(DOING, Optional.empty(), false, 0)));
  }

  private static ProcessTask openStep() {
    return new ProcessTask(TASK, RUN, OWNER, "Etapa", TaskState.OPEN);
  }

  private static Card delegatedChild(ColumnId column) {
    return card(column).withDelegation(
        Optional.of(new StepDelegation(TASK, OWNER, RUN)));
  }

  private static CardMove toDone(Card card) {
    return CardMove.of(card, column(DOING, Optional.empty(), false, 1),
        Slot.atEnd(column(DONE, Optional.empty(), false, 0)), BY);
  }

  @Test
  void readsHowTheStepIsResolved() {
    assertEquals(Optional.of(TaskResolution.CHOOSE),
        TaskResolution.of("choose"));
    assertEquals(Optional.empty(), TaskResolution.of("guess"));
    assertEquals("complete", TaskResolution.COMPLETE.value());
  }

  @Test
  void tellsWhenTheStepAsksForDataAndStillWaitsForTheDecision() {
    ProcessTask choosing = new ProcessTask(TASK, RUN, OWNER, "Etapa",
        TaskState.BLOCKED, TaskResolution.CHOOSE, false);
    ProcessTask withField = new ProcessTask(TASK, RUN, OWNER, "Etapa",
        TaskState.DECIDED, TaskResolution.COMPLETE, true);

    assertFalse(openStep().needsInput());
    assertTrue(openStep().isPending());
    assertTrue(choosing.needsInput());
    assertTrue(choosing.isPending());
    assertTrue(withField.needsInput());
    assertFalse(withField.isPending());
  }

  @Test
  void leavesTheMoveAsItIsWhenItDoesNotConcludeAStep() {
    CardMove unmoved = CardMove.unmoved(delegatedChild(DOING));
    CardMove undelegated = toDone(card(DOING));
    CardMove delegated = toDone(delegatedChild(DOING));

    assertSame(unmoved, CardDelegating.requestCompletion(unmoved,
        Optional.of(openStep()), NO_GRANTS, BY));
    assertSame(undelegated, CardDelegating.requestCompletion(undelegated,
        Optional.of(openStep()), NO_GRANTS, BY));
    assertSame(delegated, CardDelegating.requestCompletion(delegated,
        Optional.empty(), NO_GRANTS, BY));
  }

  @Test
  void keepsTheCardThatNoLongerExecutesTheTask() {
    Card plain = card(DOING);
    Card other = delegatedChild(DOING);

    assertTrue(CardDelegating.release(plain, TASK, TaskAction.COMPLETE, BY)
        .isEmpty());
    assertTrue(CardDelegating.release(other, new TaskId("run-1.token-9"),
        TaskAction.COMPLETE, BY).isEmpty());
  }
}
