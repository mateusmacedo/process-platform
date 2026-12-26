package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.application.service.BindingSamples;
import dev.processplatform.board.core.domain.model.CardFact.RunStartRequested;

class CardRunningTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId BOARD = new BoardId("b-1");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final Instant AT = Instant.parse("2026-12-05T12:00:00Z");
  private static final Actor ANA = Actor.of(new PersonId("p-ana"));
  private static final CommandContext CONTEXT = new CommandContext(ANA,
      new IdempotencyKey("key-1"), "hash-1", "corr-1");
  private static final Authorship BY = new Authorship(WORKSPACE, ANA, AT);
  private static final BoardBindingVersion BINDING = BindingSamples.version(
      BOARD, BindingSamples.REVIEW, 3,
      BindingSamples.terms(DOING, new MilestoneColumn("Em análise", DOING),
          new MilestoneColumn("Aprovado", TODO)));
  private static final CardRunning.Start START = new CardRunning.Start(
      new RunId("run-1"), BINDING, RunTrigger.COLUMN);

  private static Card card() {
    return new Card(new CardId("card-1"), BOARD, DOING, 7, Position.first(),
        "Contrato", "", Optional.empty(), CardFieldValues.none(), List.of(),
        Optional.empty(), Checklist.none(), Optional.empty(), Optional.empty(),
        0, new Revision(4));
  }

  @Test
  void reservesTheRunAndRequestsTheStartWithTheBindingVersion() {
    Change<Card> change = CardRunning.reserve(card(), START, CONTEXT, BY);

    RunReservation reserved = change.state().run().orElseThrow();
    assertEquals(new RunReservation(new RunId("run-1"), BindingSamples.REVIEW,
        3, BindingSamples.PROCESS, RunTrigger.COLUMN, "p-ana",
        new IdempotencyKey("key-1"), AT), reserved);
    assertEquals(List.of(new RunStartRequested(
        new Occurrence("w-1", "card-1", "p-ana", AT.toString()), "run-1",
        "card-1", "b-1", "contract-review", 3, "proc-contratos", 5,
        List.of("Em análise", "Aprovado"), "column", null)), change.facts());
    assertEquals("run.start-requested.v1", change.facts().get(0).type());
  }

  @Test
  void requestsTheStartWithTheCardAssigneeOfThatMoment() {
    Card assigned = card().withAssignee(Optional.of(new PersonId("p-bia")));

    Change<Card> change = CardRunning.reserve(assigned, START, CONTEXT, BY);

    RunStartRequested requested = (RunStartRequested) change.facts().get(0);
    assertEquals("p-bia", requested.cardAssignee());
  }

  @Test
  void requestsTheStartTheColumnBindingChose() {
    BindingTrigger choosing = new BindingTrigger.ByColumn(DOING,
        CardTypeMatch.any(), Optional.of("start-desk"));
    BoardBindingVersion binding = BindingSamples.version(BOARD,
        BindingSamples.REVIEW, 1, BindingSamples.terms(choosing));

    Change<Card> change = CardRunning.reserve(card(), new CardRunning.Start(
        new RunId("run-1"), binding, RunTrigger.MANUAL), CONTEXT, BY);

    RunStartRequested requested = (RunStartRequested) change.facts().get(0);
    assertEquals(RunStartPoint.plain("start-desk"), requested.start());
    assertNull(requested.occurrenceId());
  }

  @Test
  void requestsTheStartOfTheOccurrenceWithWhatTheEventBrought() {
    BoardBindingVersion binding = BindingSamples.byEvent(BOARD,
        BindingSamples.REVIEW, 2, BindingSamples.byEvent(DOING),
        BindingSamples.message("start-order", "pedido"));
    RunStartPoint point = RunStartPoint.byEvent("start-order",
        ProcessStart.Kind.MESSAGE, "def-start-order", Map.of("total", 10));

    Change<Card> change = CardRunning.reserve(card(),
        CardRunning.Start.byEvent(new RunId("run-1"), binding,
            new EventOccurrence("occurrence-1", point)),
        CONTEXT, BY);

    assertEquals(RunTrigger.EVENT,
        change.state().run().orElseThrow().trigger());
    RunStartRequested requested = (RunStartRequested) change.facts().get(0);
    assertEquals("event", requested.trigger());
    assertEquals("occurrence-1", requested.occurrenceId());
    assertEquals(point, requested.start());
    assertNull(requested.withoutEventData().start().values());
    assertEquals("start-order",
        requested.withoutEventData().start().nodeId());
  }

  @Test
  void refusesASecondRunWhileTheCardHasOne() {
    Card running = CardRunning.reserve(card(), START, CONTEXT, BY).state();
    CommandContext other = new CommandContext(ANA,
        new IdempotencyKey("key-2"), "hash-2", "corr-2");

    BoardError error = assertThrows(BoardError.class,
        () -> CardRunning.reserve(running, START, other, BY));

    assertEquals(BoardError.Code.CARD_HAS_ACTIVE_RUN, error.code());
  }

  @Test
  void keepsTheReservationOfTheSameRequestWithoutChange() {
    Card running = CardRunning.reserve(card(), START, CONTEXT, BY).state();
    CardRunning.Start again = new CardRunning.Start(new RunId("run-2"),
        BINDING, RunTrigger.COLUMN);

    Change<Card> change = CardRunning.reserve(running, again, CONTEXT, BY);

    assertTrue(change.isEmpty());
    assertEquals(new RunId("run-1"), change.state().run().orElseThrow().run());
  }

  @Test
  void refusesTheArchivedCard() {
    Card archived = card().withArchival(
        Optional.of(new Archival(AT, new CardId("card-1"))));

    BoardError error = assertThrows(BoardError.class,
        () -> CardRunning.reserve(archived, START, CONTEXT, BY));

    assertEquals(BoardError.Code.CONFLICT, error.code());
  }

  @Test
  void keepsTheReservationThroughTheOtherChangesOfTheCard() {
    Card running = CardRunning.reserve(card(), START, CONTEXT, BY).state();

    Card moved = running.moveTo(TODO, Position.first(), BY).state();

    assertEquals(running.run(), moved.run());
  }
}
