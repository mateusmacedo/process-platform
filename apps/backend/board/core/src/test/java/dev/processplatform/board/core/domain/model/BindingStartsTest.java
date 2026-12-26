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

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.FieldRefusal;
import dev.processplatform.board.core.application.service.BindingSamples;
import dev.processplatform.board.core.domain.model.BindingFact.BindingActivated;

/** O Início por onde o vínculo começa e o que o vínculo por evento segura. */
class BindingStartsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId BOARD = new BoardId("b-1");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DONE = new ColumnId("c-done");
  private static final Instant AT = Instant.parse("2026-12-05T12:00:00Z");
  private static final Authorship BY = new Authorship(WORKSPACE,
      Actor.of(new PersonId("p-ana")), AT);
  private static final Board BOARD_READ = new Board(BOARD, WORKSPACE,
      "Compras", CodePrefix.standard(), BoardRules.none(), Optional.of(DONE),
      BoardLabels.none(), 1, 0, new Revision(1));
  private static final BoardColumns COLUMNS = new BoardColumns(
      List.of(column(TODO, Position.first()),
          column(DONE, Position.after(Position.first()).orElseThrow())));
  private static final ProcessStart BY_HAND = ProcessStart.plain("start-hand",
      "Pedido");
  private static final ProcessStart BY_DESK = ProcessStart.plain("start-desk",
      "Balcão");
  private static final ProcessStart MONTHLY = BindingSamples
      .timer("start-month");
  private static final ProcessStart ORDERED = BindingSamples
      .message("start-order", "pedido-recebido");
  private static final BindingTerms BY_EVENT = BindingSamples.byEvent(TODO);

  private static Column column(ColumnId id, Position position) {
    return new Column(id, BOARD, id.value(), position, Optional.empty(), false,
        false, 0, Optional.empty(), new Revision(1));
  }

  private static PublishedVersion published(ProcessStart... starts) {
    return new PublishedVersion(BindingSamples.PROCESS, true, Set.of(),
        List.of(starts));
  }

  private static BindingActivation activation(PublishedVersion published,
      EventStartClaim.Held... claimed) {
    return new BindingActivation(BOARD_READ, COLUMNS, Set.of(),
        BoardBindings.none(), Optional.of(published), Optional.empty(),
        List.of(claimed));
  }

  private static BindingTerms startingAt(String nodeId) {
    return BindingSamples.terms(new BindingTrigger.ByColumn(TODO,
        CardTypeMatch.any(), Optional.of(nodeId)));
  }

  private static List<FieldRefusal> refused(BindingActivation activation,
      BindingTerms terms) {
    BoardError error = assertThrows(BoardError.class,
        () -> activation.activate(BindingSamples.REVIEW, terms, BY));
    assertEquals(BoardError.Code.BINDING_INVALID, error.code());
    return error.fields();
  }

  private static EventStartClaim.Held heldBy(BoardId board, String key,
      EventStartClaim.Subject subject, String name) {
    return new EventStartClaim.Held(
        new EventStartClaim(subject, name, board, new BindingKey(key)),
        "Vendas");
  }

  @Test
  void startsAtTheOnlyPlainStartWithoutAskingForAChoice() {
    BindingTerms terms = BindingSamples.terms(TODO);

    BoardBindingVersion activated = activation(published(BY_HAND, MONTHLY))
        .activate(BindingSamples.REVIEW, terms, BY).state();

    assertEquals(terms, activated.terms());
    assertEquals(List.of(), activated.eventStarts());
    assertEquals(List.of(), activated.claims());
  }

  @Test
  void acceptsAVersionDescribedWithoutStarts() {
    BoardBindingVersion activated = activation(published())
        .activate(BindingSamples.REVIEW, BindingSamples.terms(TODO), BY)
        .state();

    assertEquals(1, activated.version());
  }

  @Test
  void asksForTheStartWhenTheVersionHasMoreThanOneWithoutAnEvent() {
    List<FieldRefusal> refusals = refused(
        activation(published(BY_HAND, BY_DESK)), BindingSamples.terms(TODO));

    assertEquals(List.of(new FieldRefusal("startNodeId", "A versão 5 do"
        + " processo tem 2 inícios sem gatilho: escolha por qual deles o"
        + " vínculo começa.")), refusals);
  }

  @Test
  void keepsTheChosenStart() {
    BoardBindingVersion activated = activation(published(BY_HAND, BY_DESK))
        .activate(BindingSamples.REVIEW, startingAt("start-desk"), BY)
        .state();

    assertEquals(startingAt("start-desk"), activated.terms());
  }

  @Test
  void refusesAChosenStartThatDoesNotExistOrWaitsForAnEvent() {
    BindingActivation activation = activation(published(BY_HAND, MONTHLY));

    assertEquals(
        List.of(new FieldRefusal("startNodeId",
            "O início escolhido não existe na versão 5 do processo.")),
        refused(activation, startingAt("start-gone")));
    assertEquals(
        List.of(new FieldRefusal("startNodeId", "O início escolhido começa"
            + " por evento: escolha um sem gatilho.")),
        refused(activation, startingAt("start-month")));
  }

  @Test
  void refusesAColumnBindingOfAProcessThatOnlyStartsByEvent() {
    assertEquals(
        List.of(new FieldRefusal("processVersion", "A versão 5 do processo só"
            + " começa por evento: use um vínculo por evento.")),
        refused(activation(published(MONTHLY)), BindingSamples.terms(TODO)));
  }

  @Test
  void activatesByEventWithTheStartsTheProcessWaitsFor() {
    Change<BoardBindingVersion> change = activation(
        published(BY_HAND, MONTHLY, ORDERED))
        .activate(BindingSamples.REVIEW, BY_EVENT, BY);

    BoardBindingVersion activated = change.state();
    assertTrue(activated.startsByEvent());
    assertEquals(List.of(MONTHLY, ORDERED), activated.eventStarts());
    assertEquals(List.of(new BindingActivated(
        new Occurrence("w-1", "b-1/contract-review", "p-ana", AT.toString()),
        "b-1", "contract-review", 1, "proc-contratos", 5, "event")),
        change.facts());
  }

  @Test
  void refusesByEventAVersionWithoutAnEventStart() {
    assertEquals(
        List.of(new FieldRefusal("processVersion", "A versão 5 do processo"
            + " não tem início por evento: publique uma versão nova com"
            + " ele.")),
        refused(activation(published(BY_HAND)), BY_EVENT));
  }

  @Test
  void refusesTheBirthInTheDoneColumn() {
    assertEquals("triggerColumnId",
        refused(activation(published(MONTHLY)), BindingSamples.byEvent(DONE))
            .get(0).name());
  }

  @Test
  void refusesAnotherEventBindingOfTheSameProcessInTheWorkspace() {
    EventStartClaim.Held held = heldBy(new BoardId("b-2"), "fechamento",
        EventStartClaim.Subject.PROCESS, "proc-contratos");

    assertEquals(
        List.of(new FieldRefusal("processId", "O processo já inicia por"
            + " evento: o vínculo fechamento do quadro Vendas está ativo.")),
        refused(activation(published(MONTHLY), held), BY_EVENT));
  }

  @Test
  void refusesTheMessageThatStartsAnotherProcessSayingWhichBindingHasIt() {
    EventStartClaim.Held held = heldBy(BOARD, "vendas",
        EventStartClaim.Subject.MESSAGE, "pedido-recebido");

    assertEquals(
        List.of(new FieldRefusal("processVersion", "A mensagem"
            + " pedido-recebido já inicia outro processo: o vínculo vendas do"
            + " quadro Vendas a recebe.")),
        refused(activation(published(ORDERED), held), BY_EVENT));
  }

  @Test
  void acceptsWhatTheBindingItselfAlreadyHolds() {
    EventStartClaim.Held own = heldBy(BOARD, "contract-review",
        EventStartClaim.Subject.PROCESS, "proc-contratos");
    EventStartClaim.Held unrelated = heldBy(BOARD, "vendas",
        EventStartClaim.Subject.MESSAGE, "outra-mensagem");

    BoardBindingVersion activated = activation(published(ORDERED), own,
        unrelated).activate(BindingSamples.REVIEW, BY_EVENT, BY).state();

    assertEquals(1, activated.version());
  }

  @Test
  void holdsTheProcessAndEachMessageOnceAndNeverTheSignal() {
    BoardBindingVersion binding = BindingSamples.byEvent(BOARD,
        BindingSamples.REVIEW, 1, BY_EVENT, MONTHLY, ORDERED,
        BindingSamples.message("start-again", "pedido-recebido"),
        BindingSamples.signal("start-open", "mercado-aberto"));

    assertEquals(
        List.of(claim(EventStartClaim.Subject.PROCESS, "proc-contratos"),
            claim(EventStartClaim.Subject.MESSAGE, "pedido-recebido")),
        binding.claims());
    assertEquals(List.of(), binding.removed(BY).state().claims());
  }

  @Test
  void releasesOnlyWhatTheNextVersionNoLongerHolds() {
    BoardBindingVersion previous = BindingSamples.byEvent(BOARD,
        BindingSamples.REVIEW, 1, BY_EVENT, ORDERED);
    BoardBindingVersion next = BindingSamples.byEvent(BOARD,
        BindingSamples.REVIEW, 2, BY_EVENT, MONTHLY);

    EventStartClaim.Changes changes = EventStartClaim.Changes
        .between(Optional.of(previous), next);

    assertEquals(
        List.of(claim(EventStartClaim.Subject.PROCESS, "proc-contratos")),
        changes.held());
    assertEquals(
        List.of(claim(EventStartClaim.Subject.MESSAGE, "pedido-recebido")),
        changes.released());
    assertEquals(EventStartClaim.Changes.none(), EventStartClaim.Changes
        .between(Optional.empty(), BindingSamples.version(BOARD,
            BindingSamples.REVIEW, 1, BindingSamples.terms(TODO))));
  }

  @Test
  void refusesTheManualStartOfAnEventBinding() {
    BoardBindings bindings = new BoardBindings(
        List.of(BindingSamples.byEvent(BOARD, BindingSamples.REVIEW, 1,
            BY_EVENT, MONTHLY)));
    Card card = Card.create(new CardId("k-1"), BOARD, TODO, 1,
        Position.first(), "Comprar", "", BY).state();

    BoardError error = assertThrows(BoardError.class,
        () -> bindings.requireFor(BindingSamples.REVIEW, card));

    assertEquals("bindingKey", error.fields().get(0).name());
    assertEquals(Optional.empty(), bindings.triggeredBy(BOARD_READ, card));
  }

  @Test
  void waitsOnlyForTheEventsOfItsStarts() {
    BoardBindingVersion byEvent = BindingSamples.byEvent(BOARD,
        BindingSamples.REVIEW, 1,
        BindingSamples.byEvent(new ColumnId("c-doing")),
        BindingSamples.timer("monthly"));
    BoardBindingVersion byColumn = BindingSamples.version(BOARD,
        BindingSamples.REVIEW, 1,
        BindingSamples.terms(new ColumnId("c-doing")));

    assertTrue(byEvent.waitsFor("monthly"));
    assertFalse(byEvent.waitsFor("order"));
    assertFalse(byColumn.waitsFor("monthly"));
  }

  private static EventStartClaim claim(EventStartClaim.Subject subject,
      String name) {
    return new EventStartClaim(subject, name, BOARD, BindingSamples.REVIEW);
  }
}
