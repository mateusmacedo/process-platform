package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.FieldRefusal;
import dev.processplatform.board.core.application.service.BindingSamples;
import dev.processplatform.board.core.domain.model.CardFact.CardMoved;
import dev.processplatform.board.core.domain.model.CardFact.RunStartRequested;

class BoardBindingsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId BOARD = new BoardId("b-1");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final ColumnId DONE = new ColumnId("c-done");
  private static final CardTypeId ORDER = new CardTypeId("t-pedido");
  private static final Instant AT = Instant.parse("2026-12-05T12:00:00Z");
  private static final Actor ANA = Actor.of(new PersonId("p-ana"));
  private static final CommandContext CONTEXT = new CommandContext(ANA,
      new IdempotencyKey("key-1"), "hash-1", "corr-1");
  private static final Authorship BY = new Authorship(WORKSPACE, ANA, AT);
  private static final Board WITH_DONE = new Board(BOARD, WORKSPACE, "Compras",
      CodePrefix.standard(), BoardRules.none(), Optional.of(DONE),
      BoardLabels.none(), 1, 0, new Revision(1));
  private static final RunId RUN = new RunId("run-1");

  private static BoardBindingVersion bound(String key, ColumnId column,
      CardTypeMatch match) {
    return BindingSamples.version(BOARD, new BindingKey(key), 1,
        BindingSamples.terms(new BindingTrigger.ByColumn(column, match)));
  }

  private static Card card(ColumnId column, Optional<CardTypeId> type) {
    return new Card(new CardId("card-1"), BOARD, column, 1, Position.first(),
        "Contrato", "", type, CardFieldValues.none(), List.of(),
        Optional.empty(), Checklist.none(), Optional.empty(), Optional.empty(),
        0, new Revision(1));
  }

  private static Column column(ColumnId id) {
    return new Column(id, BOARD, id.value(), Position.first(), Optional.empty(),
        false, false, 1, Optional.empty(), new Revision(1));
  }

  private static CardMove moved(Card card, ColumnId to) {
    return CardMove.of(card, column(card.column()), Slot.atEnd(column(to)),
        BY);
  }

  @Test
  void keepsTheBindingsInTheOrderOfTheKeys() {
    BoardBindings bindings = new BoardBindings(List.of(
        bound("zeta", TODO, CardTypeMatch.any()),
        bound("alfa", DOING, CardTypeMatch.any())));

    assertEquals("alfa", bindings.current().get(0).key().value());
    assertEquals(Optional.of(bindings.current().get(1)),
        bindings.find(new BindingKey("zeta")));
    assertEquals(Optional.empty(), bindings.find(new BindingKey("beta")));
  }

  @Test
  void givesTheBindingOfTheManualStartWhenItServesTheCardType() {
    BoardBindings bindings = new BoardBindings(
        List.of(bound("pedidos", DOING, CardTypeMatch.of(ORDER))));

    assertEquals("pedidos", bindings.requireFor(new BindingKey("pedidos"),
        card(TODO, Optional.of(ORDER))).key().value());
  }

  @Test
  void refusesTheManualStartByAMissingBindingOrAnotherType() {
    BoardBindings bindings = new BoardBindings(
        List.of(bound("pedidos", DOING, CardTypeMatch.of(ORDER))));
    Card untyped = card(TODO, Optional.empty());

    BindingKey unknown = new BindingKey("outro");
    BoardError missing = assertThrows(BoardError.class,
        () -> bindings.requireFor(unknown, untyped));
    BindingKey orders = new BindingKey("pedidos");
    BoardError otherType = assertThrows(BoardError.class,
        () -> bindings.requireFor(orders, untyped));

    assertEquals(BoardError.Code.BINDING_INVALID, missing.code());
    assertEquals(
        List.of(new FieldRefusal("bindingKey",
            "O quadro não tem o vínculo outro.")),
        missing.fields());
    assertEquals(List.of(new FieldRefusal("bindingKey",
        "O vínculo pedidos não vale para cartões deste tipo.")),
        otherType.fields());
  }

  @Test
  void prefersTheBindingOfTheCardTypeOverTheOneOfAnyType() {
    BoardBindingVersion anyType = bound("a-qualquer", DOING,
        CardTypeMatch.any());
    BoardBindingVersion orders = bound("b-pedidos", DOING,
        CardTypeMatch.of(ORDER));
    BoardBindingVersion standard = bound("c-padrao", DOING,
        CardTypeMatch.standard());
    BoardBindings bindings = new BoardBindings(
        List.of(anyType, orders, standard));

    assertEquals(Optional.of(orders), bindings.triggeredBy(WITH_DONE,
        card(DOING, Optional.of(ORDER))));
    assertEquals(Optional.of(standard),
        bindings.triggeredBy(WITH_DONE, card(DOING, Optional.empty())));
    assertEquals(Optional.of(anyType), bindings.triggeredBy(WITH_DONE,
        card(DOING, Optional.of(new CardTypeId("t-outro")))));
    assertEquals(Optional.empty(),
        bindings.triggeredBy(WITH_DONE, card(TODO, Optional.empty())));
  }

  @Test
  void neverFiresInTheDoneColumn() {
    BoardBindings bindings = new BoardBindings(
        List.of(bound("conclusao", DONE, CardTypeMatch.any())));

    assertEquals(Optional.empty(),
        bindings.triggeredBy(WITH_DONE, card(DONE, Optional.empty())));
  }

  @Test
  void reservesTheRunWhenAPersonPutsTheCardInTheTriggerColumn() {
    BoardBindings bindings = new BoardBindings(
        List.of(bound("revisao", DOING, CardTypeMatch.any())));
    Card read = card(TODO, Optional.empty());

    CardMove started = bindings.startingOnEntry(read, moved(read, DOING),
        WITH_DONE, RUN, CONTEXT, BY);

    List<DomainFact> facts = started.card().facts();
    assertTrue(facts.get(0) instanceof CardMoved);
    RunStartRequested requested = (RunStartRequested) facts.get(1);
    assertEquals("run-1", requested.runId());
    assertEquals("column", requested.trigger());
    assertEquals(RUN, started.card().state().run().orElseThrow().run());
    assertEquals(2, started.columns().size());
  }

  @Test
  void leavesTheMoveAloneWithoutTriggerOrWhenTheCardAlreadyRuns() {
    BoardBindings bindings = new BoardBindings(
        List.of(bound("revisao", DOING, CardTypeMatch.any())));
    Card read = card(TODO, Optional.empty());
    Card running = CardRunning.reserve(read,
        new CardRunning.Start(new RunId("run-0"),
            bindings.current().get(0), RunTrigger.MANUAL),
        CONTEXT, BY).state();
    CommandContext bySystem = new CommandContext(Actor.system(),
        new IdempotencyKey("event-1"), "hash", "corr");
    CardMove toDoing = moved(read, DOING);
    CardMove toDone = moved(read, DONE);
    CardMove runningToDoing = moved(running, DOING);
    CardMove sameColumn = moved(read, TODO);
    CardMove unmoved = CardMove.unmoved(read);

    assertSame(toDoing, bindings.startingOnEntry(read, toDoing, WITH_DONE,
        RUN, bySystem, BY));
    assertSame(toDone, bindings.startingOnEntry(read, toDone, WITH_DONE, RUN,
        CONTEXT, BY));
    assertSame(runningToDoing, bindings.startingOnEntry(running,
        runningToDoing, WITH_DONE, RUN, CONTEXT, BY));
    assertSame(sameColumn, bindings.startingOnEntry(read, sameColumn,
        WITH_DONE, RUN, CONTEXT, BY));
    assertSame(unmoved, bindings.startingOnEntry(read, unmoved, WITH_DONE,
        RUN, CONTEXT, BY));
    assertSame(toDoing, BoardBindings.none().startingOnEntry(read, toDoing,
        WITH_DONE, RUN, CONTEXT, BY));
  }

  @Test
  void reservesTheRunWhenAPersonCreatesTheCardInTheTriggerColumn() {
    BoardBindings bindings = new BoardBindings(
        List.of(bound("revisao", DOING, CardTypeMatch.any())));
    Change<Card> born = Change.none(card(DOING, Optional.empty()));

    Change<Card> started = bindings.startingOnBirth(born, WITH_DONE, RUN,
        CONTEXT, BY);

    RunStartRequested requested = (RunStartRequested) started.facts().get(0);
    assertEquals("run-1", requested.runId());
    assertEquals("column", requested.trigger());
    assertEquals(RUN, started.state().run().orElseThrow().run());
  }

  @Test
  void leavesTheBirthAloneWithoutTriggerOrWhenARuleCreatesTheCard() {
    BoardBindings bindings = new BoardBindings(
        List.of(bound("revisao", DOING, CardTypeMatch.any())));
    CommandContext bySystem = new CommandContext(Actor.system(),
        new IdempotencyKey("event-1"), "hash", "corr");
    Change<Card> inDoing = Change.none(card(DOING, Optional.empty()));
    Change<Card> inTodo = Change.none(card(TODO, Optional.empty()));

    assertSame(inDoing,
        bindings.startingOnBirth(inDoing, WITH_DONE, RUN, bySystem, BY));
    assertSame(inTodo,
        bindings.startingOnBirth(inTodo, WITH_DONE, RUN, CONTEXT, BY));
  }
}
