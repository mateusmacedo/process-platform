package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.application.service.RunScheduledAutomations.Outcome;
import dev.processplatform.board.core.application.service.RunScheduledAutomations.Report;
import dev.processplatform.board.core.application.service.RunScheduledAutomations.ScheduleRun;
import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.Automation.Definition;
import dev.processplatform.board.core.domain.model.AutomationAction;
import dev.processplatform.board.core.domain.model.AutomationAction.CardSubject;
import dev.processplatform.board.core.domain.model.AutomationAction.ColumnTarget;
import dev.processplatform.board.core.domain.model.AutomationExecution;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.AutomationScope;
import dev.processplatform.board.core.domain.model.AutomationTrigger;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.ScheduledAutomation;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

class RunScheduledAutomationsTest {

  private static final Instant CREATED = Instant.parse("2026-12-17T10:00:00Z");
  private static final Instant FIRST_FIRE = CREATED.plus(Duration.ofMinutes(1));
  private static final Instant SECOND_FIRE = FIRST_FIRE
      .plus(Duration.ofMinutes(1));
  private static final AutomationId AGENDA = new AutomationId("a-agenda");
  private static final List<AutomationAction> MOVE_TO_DOING = List.of(
      new AutomationAction.MoveCard(CardSubject.EVENT_CARD,
          new ColumnTarget.Fixed(DOING)));

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final FakeExpressionEngine engine = new FakeExpressionEngine();
  private final InMemoryAutomationExecutions executions = new InMemoryAutomationExecutions();
  private RacingAutomations automations;

  @BeforeEach
  void setUp() {
    automations = new RacingAutomations(purchases.log,
        RacingAutomations.Race.NONE);
    automations.put(WORKSPACE, agenda(true, ID, MOVE_TO_DOING));
  }

  @Test
  void noDueScheduleRunsNothing() {
    Report report = run(FIRST_FIRE.minusSeconds(1));

    assertEquals(List.of(), report.runs());
  }

  @Test
  void aDueScheduleRunsTheActionsOnEachCardOfItsColumnOnce() {
    putCardsInTodo(2);

    Report report = run(FIRST_FIRE);

    ScheduleRun run = report.runs().get(0);
    assertEquals(Outcome.RAN, run.outcome());
    assertEquals(2, run.cardsRead());
    assertFalse(run.truncated());
    assertEquals(2, run.cards().size());
    assertEquals(DOING, card("card-1").column());
    assertEquals(DOING, card("card-2").column());
    assertEquals(List.of(), dueAt(FIRST_FIRE));
  }

  @Test
  void aRunBeforeTheNextFireDoesNothingAgain() {
    putCardsInTodo(1);
    run(FIRST_FIRE);

    Report again = run(FIRST_FIRE.plusSeconds(30));

    assertEquals(List.of(), again.runs());
  }

  @Test
  void aLostAdvanceRunsNothing() {
    putCardsInTodo(1);
    automations = new RacingAutomations(purchases.log,
        RacingAutomations.Race.OTHER_ADVANCES);
    automations.put(WORKSPACE, agenda(true, ID, MOVE_TO_DOING));

    Report report = run(FIRST_FIRE);

    assertEquals(Outcome.LOST_RACE, report.runs().get(0).outcome());
    assertEquals(TODO, card("card-1").column());
  }

  @Test
  void aScheduleDisabledBetweenReadAndAdvanceDoesNotRun() {
    putCardsInTodo(1);
    automations = new RacingAutomations(purchases.log,
        RacingAutomations.Race.DISABLED_FIRST);
    automations.put(WORKSPACE, agenda(true, ID, MOVE_TO_DOING));

    Report report = run(FIRST_FIRE);

    assertEquals(Outcome.LOST_RACE, report.runs().get(0).outcome());
    assertEquals(TODO, card("card-1").column());
    assertEquals(List.of(), dueAt(SECOND_FIRE));
  }

  @Test
  void aRemovedAutomationDoesNotRun() {
    putCardsInTodo(1);
    automations = new RacingAutomations(purchases.log,
        RacingAutomations.Race.GONE_ON_READ);
    automations.put(WORKSPACE, agenda(true, ID, MOVE_TO_DOING));

    Report report = run(FIRST_FIRE);

    assertEquals(Outcome.DISABLED, report.runs().get(0).outcome());
    assertEquals(TODO, card("card-1").column());
  }

  @Test
  void aScheduleSwitchedOffWhenReadDoesNotRun() {
    putCardsInTodo(1);
    automations = new RacingAutomations(purchases.log,
        RacingAutomations.Race.DISABLED_ON_READ);
    automations.put(WORKSPACE, agenda(true, ID, MOVE_TO_DOING));

    Report report = run(FIRST_FIRE);

    assertEquals(Outcome.DISABLED, report.runs().get(0).outcome());
    assertEquals(TODO, card("card-1").column());
  }

  @Test
  void anAutomationThatIsNoLongerAScheduleDoesNotRun() {
    putCardsInTodo(1);
    automations = new RacingAutomations(purchases.log,
        RacingAutomations.Race.EVENT_ON_READ);
    automations.put(WORKSPACE, agenda(true, ID, MOVE_TO_DOING));

    Report report = run(FIRST_FIRE);

    assertEquals(Outcome.DISABLED, report.runs().get(0).outcome());
    assertEquals(TODO, card("card-1").column());
  }

  @Test
  void aFailureWithoutMessageIsReportedByItsKind() {
    putCardsInTodo(1);
    automations = new RacingAutomations(purchases.log,
        RacingAutomations.Race.FAILS_WITHOUT_MESSAGE);
    automations.put(WORKSPACE, agenda(true, ID, MOVE_TO_DOING));

    Report report = run(FIRST_FIRE);

    assertEquals(Outcome.FAILED, report.runs().get(0).outcome());
    assertEquals("IllegalStateException",
        report.runs().get(0).failure().orElseThrow());
  }

  @Test
  void aLongIdentifierKeepsItsOneExecutionWithinTheKeyLimit() {
    String longPrefix = "card-" + "x".repeat(60) + "-";
    putCardsInTodo(1, longPrefix);

    Report report = run(FIRST_FIRE);
    Report again = run(FIRST_FIRE.plusSeconds(30));

    assertEquals(Outcome.RAN, report.runs().get(0).outcome());
    assertTrue(report.runs().get(0).cards().get(0).execution().isPresent());
    assertEquals(DOING, card(longPrefix + "1").column());
    assertEquals(List.of(), again.runs());
  }

  @Test
  void aColumnWithMoreThanFiftyCardsIsTruncated() {
    putCardsInTodo(51);

    Report report = run(FIRST_FIRE);

    ScheduleRun run = report.runs().get(0);
    assertEquals(Outcome.RAN, run.outcome());
    assertTrue(run.truncated());
    assertEquals(RunScheduledAutomations.CARDS_PER_RUN, run.cardsRead());
    assertEquals(RunScheduledAutomations.CARDS_PER_RUN, run.cards().size());
    assertEquals(DOING, card("card-50").column());
    assertEquals(TODO, card("card-51").column());
  }

  @Test
  void aFailingActionIsAResultOfTheCardNotAnException() {
    putCardsInTodo(1);
    automations.put(WORKSPACE, agenda(true, ID, List.of(
        new AutomationAction.MoveCard(CardSubject.EVENT_CARD,
            new ColumnTarget.Fixed(new ColumnId("c-missing"))))));

    Report report = run(FIRST_FIRE);

    ScheduleRun run = report.runs().get(0);
    assertEquals(Outcome.RAN, run.outcome());
    AutomationExecution execution = run.cards().get(0).execution()
        .orElseThrow();
    assertEquals(AutomationExecution.Status.RAN, execution.status());
    assertEquals(AutomationExecution.ActionOutcome.FAILED,
        execution.actions().get(0).outcome());
  }

  @Test
  void aLateClockDoesNotAccumulateTheMissedFires() {
    putCardsInTodo(1);
    Instant tenMinutesLate = FIRST_FIRE.plus(Duration.ofMinutes(10))
        .plusSeconds(30);
    Instant elevenMinutes = FIRST_FIRE.plus(Duration.ofMinutes(11));

    Report report = run(tenMinutesLate);

    assertEquals(Outcome.RAN, report.runs().get(0).outcome());
    assertEquals(List.of(new ScheduledAutomation(WORKSPACE, ID, AGENDA,
        elevenMinutes)), dueAt(elevenMinutes));
    assertEquals(List.of(), dueAt(tenMinutesLate));
  }

  @Test
  void aStoreFailureIsAResultOfTheSchedule() {
    putCardsInTodo(1);
    automations = new RacingAutomations(purchases.log,
        RacingAutomations.Race.FAILS_ON_ADVANCE);
    automations.put(WORKSPACE, agenda(true, ID, MOVE_TO_DOING));

    Report report = run(FIRST_FIRE);

    ScheduleRun run = report.runs().get(0);
    assertEquals(Outcome.FAILED, run.outcome());
    assertEquals("store down", run.failure().orElseThrow());
    assertEquals(TODO, card("card-1").column());
  }

  @Test
  void aScheduleOfAGoneBoardStopsWithoutRunning() {
    putCardsInTodo(1);
    automations.put(WORKSPACE, agenda(true, new BoardId("b-gone"),
        MOVE_TO_DOING));

    Report report = run(FIRST_FIRE);

    assertEquals(Outcome.BOARD_MISSING, report.runs().get(0).outcome());
    assertEquals(TODO, card("card-1").column());
  }

  private Report run(Instant now) {
    Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    RunAutomations runs = new RunAutomations(
        new AutomationBoardPorts(purchases.boards, purchases.columns,
            purchases.cardTypes, purchases.bindings),
        purchases.cards,
        new AutomationRulePorts(automations, engine, purchases.validator),
        executions, clock, NoWorkspaceDeleted.check());
    RunScheduledAutomations useCase = new RunScheduledAutomations(
        purchases.boards, purchases.cards, automations, runs, clock,
        NoWorkspaceDeleted.check(), (workspace, cause) -> {
        });
    return await(useCase.execute(50));
  }

  private List<ScheduledAutomation> dueAt(Instant now) {
    return await(automations.dueSchedules(now, 50));
  }

  private Card card(String id) {
    return await(purchases.cards.find(WORKSPACE, new CardId(id)));
  }

  private void putCardsInTodo(int count) {
    putCardsInTodo(count, "card-");
  }

  private void putCardsInTodo(int count, String idPrefix) {
    Position last = null;
    for (int number = 1; number <= count; number++) {
      last = last == null
          ? Position.first()
          : Position.after(last).orElseThrow();
      purchases.cards.put(WORKSPACE, PurchasesBoard.card(
          new CardId(idPrefix + number), TODO, number, last,
          "Caixa " + number));
    }
    Column todo = purchases.columns.get(WORKSPACE, TODO);
    purchases.columns.put(WORKSPACE, new Column(todo.id(), todo.board(),
        todo.name(), todo.position(), todo.wip(), todo.hidden(), todo.locked(),
        count, Optional.of(last), todo.revision()));
  }

  private static Automation agenda(boolean enabled, BoardId board,
      List<AutomationAction> actions) {
    Definition definition = new Definition("Agenda diária", enabled,
        new AutomationTrigger.Schedule(Duration.ofMinutes(1), TODO),
        Optional.empty(), actions);
    return new Automation(AGENDA, board, WORKSPACE, AutomationScope.BOARD,
        definition, CREATED, "p-ana", CREATED, "p-ana", new Revision(1));
  }

  /**
   * WHY: a corrida e o desligamento entre a leitura e o avanço são de outra
   * tentativa; o fake mostra cada um antes da escrita condicional, como o
   * DynamoDB decidiria. Em cada teste, só um deles acontece.
   */
  private static final class RacingAutomations extends InMemoryAutomations {

    enum Race {
      NONE,
      OTHER_ADVANCES,
      DISABLED_FIRST,
      GONE_ON_READ,
      DISABLED_ON_READ,
      EVENT_ON_READ,
      FAILS_ON_ADVANCE,
      FAILS_WITHOUT_MESSAGE
    }

    private final Race race;

    RacingAutomations(FactLog log, Race race) {
      super(log);
      this.race = race;
    }

    @Override
    public Uni<Automation> find(WorkspaceId workspace, BoardId board,
        AutomationId id) {
      return switch (race) {
        case GONE_ON_READ -> Uni.createFrom().nullItem();
        case DISABLED_ON_READ -> Uni.createFrom()
            .item(agenda(false, board, MOVE_TO_DOING));
        case EVENT_ON_READ -> Uni.createFrom().item(eventAutomation(board));
        default -> super.find(workspace, board, id);
      };
    }

    @Override
    public Uni<Boolean> advanceSchedule(ScheduledAutomation due,
        Instant nextFireAt) {
      if (race == Race.OTHER_ADVANCES) {
        await(super.advanceSchedule(due, nextFireAt));
      } else if (race == Race.DISABLED_FIRST) {
        put(WORKSPACE, agenda(false, due.board(), MOVE_TO_DOING));
      } else if (race == Race.FAILS_ON_ADVANCE) {
        return Uni.createFrom()
            .failure(new IllegalStateException("store down"));
      } else if (race == Race.FAILS_WITHOUT_MESSAGE) {
        return Uni.createFrom().failure(new IllegalStateException());
      }
      return super.advanceSchedule(due, nextFireAt);
    }

    private static Automation eventAutomation(BoardId board) {
      Definition definition = new Definition("Evento", true,
          new AutomationTrigger.Event("card.created", 1), Optional.empty(),
          MOVE_TO_DOING);
      return new Automation(AGENDA, board, WORKSPACE, AutomationScope.BOARD,
          definition, CREATED, "p-ana", CREATED, "p-ana", new Revision(1));
    }
  }
}
