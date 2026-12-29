package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import dev.processplatform.board.core.application.service.BindingSamples;

class BindingModelTest {

  private static final BoardId BOARD = new BoardId("b-1");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final CardTypeId ORDER = new CardTypeId("t-pedido");
  private static final Instant AT = Instant.parse("2026-12-05T12:00:00Z");

  private static Card card(ColumnId column, Optional<CardTypeId> type) {
    return new Card(new CardId("card-1"), BOARD, column, 1, Position.first(),
        "Contrato", "", type, CardFieldValues.none(), List.of(),
        Optional.empty(), Checklist.none(), Optional.empty(), Optional.empty(),
        0, new Revision(1));
  }

  @ParameterizedTest
  @ValueSource(strings = {"contract-review", "a", "r2-d2", "x9"})
  void acceptsAKeyOfLowercaseLettersDigitsAndInnerHyphens(String value) {
    assertEquals(value, new BindingKey(value).value());
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "-review", "review-", "con--tract", "Revisao",
      "revisão", "with space"})
  void refusesAMalformedKey(String value) {
    BoardError error = assertThrows(BoardError.class,
        () -> new BindingKey(value));

    assertEquals(BoardError.Code.INVALID_INPUT, error.code());
  }

  @Test
  void refusesAMissingOrTooLongKey() {
    String longest = "a".repeat(BindingKey.MAX_LENGTH);

    assertEquals(longest, new BindingKey(longest).value());
    assertThrows(BoardError.class, () -> new BindingKey(longest + "a"));
    assertThrows(BoardError.class, () -> new BindingKey(null));
  }

  @Test
  void matchesTheCardTypeByKind() {
    Optional<CardTypeId> untyped = Optional.empty();
    Optional<CardTypeId> order = Optional.of(ORDER);

    assertTrue(CardTypeMatch.any().accepts(order));
    assertTrue(CardTypeMatch.any().accepts(untyped));
    assertTrue(CardTypeMatch.standard().accepts(untyped));
    assertFalse(CardTypeMatch.standard().accepts(order));
    assertTrue(CardTypeMatch.of(ORDER).accepts(order));
    assertFalse(CardTypeMatch.of(ORDER).accepts(untyped));
    assertFalse(CardTypeMatch.any().isSpecific());
    assertTrue(CardTypeMatch.standard().isSpecific());
    assertTrue(CardTypeMatch.of(ORDER).isSpecific());
  }

  @Test
  void readsTheKindOfTheMatchByItsName() {
    assertEquals(CardTypeMatch.Kind.ANY, CardTypeMatch.Kind.of("any"));
    assertEquals(CardTypeMatch.Kind.DEFAULT, CardTypeMatch.Kind.of("default"));
    assertEquals("catalog", CardTypeMatch.Kind.of("catalog").value());
    assertThrows(BoardError.class, () -> CardTypeMatch.Kind.of("todos"));
  }

  @Test
  void asksForTheTypeOnlyInTheCatalogMatch() {
    assertThrows(BoardError.class,
        () -> new CardTypeMatch(CardTypeMatch.Kind.CATALOG, Optional.empty()));
    Optional<CardTypeId> order = Optional.of(ORDER);
    assertThrows(BoardError.class,
        () -> new CardTypeMatch(CardTypeMatch.Kind.ANY, order));
  }

  @Test
  void firesForTheCardThatIsInTheColumnWithAnAcceptedType() {
    BindingTrigger trigger = new BindingTrigger.ByColumn(DOING,
        CardTypeMatch.of(ORDER));

    assertTrue(trigger.firesFor(card(DOING, Optional.of(ORDER))));
    assertFalse(trigger.firesFor(card(TODO, Optional.of(ORDER))));
    assertFalse(trigger.firesFor(card(DOING, Optional.empty())));
    assertEquals("card.enteredColumn", BindingTrigger.ByColumn.EVENT);
    assertEquals("human", BindingTrigger.ByColumn.ORIGIN);
  }

  @Test
  void readsThePoliciesAndTriggersByTheirNames() {
    assertEquals(ManualColumnChanges.BLOCKED,
        ManualColumnChanges.of("blocked"));
    assertEquals("allowed", ManualColumnChanges.ALLOWED.value());
    assertThrows(BoardError.class, () -> ManualColumnChanges.of("free"));
    assertEquals(Optional.of(RunTrigger.MANUAL), RunTrigger.of("manual"));
    assertEquals(Optional.of(RunTrigger.AUTOMATION),
        RunTrigger.of("automation"));
    assertEquals("automation", RunTrigger.AUTOMATION.value());
    assertEquals("column", RunTrigger.COLUMN.value());
    assertEquals(Optional.empty(), RunTrigger.of("timer"));
  }

  @Test
  void refusesAProcessVersionWithoutProcessOrBelowOne() {
    assertEquals("proc-1", new ProcessVersionRef(" proc-1 ", 1).processId());
    assertThrows(BoardError.class, () -> new ProcessVersionRef(" ", 1));
    assertThrows(BoardError.class, () -> new ProcessVersionRef("proc-1", 0));
  }

  @Test
  void refusesAnEmptyOrTooLongMilestone() {
    String longest = "m".repeat(MilestoneColumn.MAX_LENGTH);

    assertEquals(longest, new MilestoneColumn(longest, DOING).milestone());
    assertThrows(BoardError.class, () -> new MilestoneColumn(" ", DOING));
    assertThrows(BoardError.class,
        () -> new MilestoneColumn(longest + "m", DOING));
  }

  @Test
  void listsTheMilestoneKeysInTheOrderOfTheBinding() {
    BindingTerms terms = BindingSamples.terms(TODO,
        new MilestoneColumn("Em análise", DOING),
        new MilestoneColumn("Aprovado", TODO));

    assertEquals(List.of("Em análise", "Aprovado"), terms.milestoneKeys());
  }

  @Test
  void refusesARepeatedMilestoneOrGuardedColumn() {
    BindingTrigger trigger = new BindingTrigger.ByColumn(TODO,
        CardTypeMatch.any());
    List<MilestoneColumn> repeated = List.of(
        new MilestoneColumn("Aprovado", DOING),
        new MilestoneColumn("Aprovado", TODO));

    assertThrows(BoardError.class,
        () -> new BindingTerms(trigger, BindingSamples.PROCESS, repeated,
            List.of(), ManualColumnChanges.ALLOWED));
    List<ColumnId> repeatedColumns = List.of(DOING, DOING);
    assertThrows(BoardError.class,
        () -> new BindingTerms(trigger, BindingSamples.PROCESS, List.of(),
            repeatedColumns, ManualColumnChanges.BLOCKED));
  }

  @Test
  void numbersTheVersionsFromOneAndShowsThemAsRevision() {
    BindingTerms terms = BindingSamples.terms(TODO);
    BoardBindingVersion second = BindingSamples.version(BOARD,
        BindingSamples.REVIEW, 2, terms);

    assertEquals(new Revision(2), second.revision());
    assertEquals("b-1/contract-review", second.aggregateId());
    assertEquals(TODO, second.trigger().column());
    assertEquals(BindingSamples.PROCESS, second.process());
    assertThrows(IllegalArgumentException.class,
        () -> BindingSamples.version(BOARD, BindingSamples.REVIEW, 0, terms));
  }

  @Test
  void knowsTheMilestonesOfThePublishedVersion() {
    PublishedVersion published = new PublishedVersion(BindingSamples.PROCESS,
        true, Set.of("Aprovado"), List.of());

    assertTrue(published.hasMilestone("Aprovado"));
    assertFalse(published.hasMilestone("Recusado"));
  }

  @Test
  void refusesABlankRunId() {
    assertThrows(IllegalArgumentException.class, () -> new RunId(" "));
  }

  @Test
  void recognizesTheReservationOfTheSameRequest() {
    IdempotencyKey key = new IdempotencyKey("key-1");
    RunId run = new RunId("run-1");
    RunReservation reservation = new RunReservation(run,
        BindingSamples.REVIEW, 1, BindingSamples.PROCESS, RunTrigger.MANUAL,
        "p-ana", key, AT);
    CommandContext same = new CommandContext(Actor.of(new PersonId("p-ana")),
        key, "hash", "corr");
    CommandContext otherKey = new CommandContext(
        Actor.of(new PersonId("p-ana")), new IdempotencyKey("key-2"), "hash",
        "corr");
    CommandContext otherPerson = new CommandContext(
        Actor.of(new PersonId("p-bia")), key, "hash", "corr");

    assertTrue(reservation.madeBy(same));
    assertFalse(reservation.madeBy(otherKey));
    assertFalse(reservation.madeBy(otherPerson));
    assertThrows(IllegalArgumentException.class,
        () -> new RunReservation(run, BindingSamples.REVIEW, 0,
            BindingSamples.PROCESS, RunTrigger.MANUAL, "p-ana", key, AT));
  }
}
