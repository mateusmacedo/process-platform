package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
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

class BindingActivationTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId BOARD = new BoardId("b-1");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final ColumnId DONE = new ColumnId("c-done");
  private static final ColumnId GONE = new ColumnId("c-gone");
  private static final CardTypeId ORDER = new CardTypeId("t-pedido");
  private static final Instant AT = Instant.parse("2026-12-05T12:00:00Z");
  private static final Authorship BY = new Authorship(WORKSPACE,
      Actor.of(new PersonId("p-ana")), AT);
  private static final Board BOARD_READ = new Board(BOARD, WORKSPACE,
      "Compras", CodePrefix.standard(), BoardRules.none(), Optional.of(DONE),
      BoardLabels.none(), 1, 0, new Revision(1));
  private static final BoardColumns COLUMNS = new BoardColumns(
      List.of(column(TODO, 0), column(DOING, 1), column(DONE, 2)));
  private static final PublishedVersion PUBLISHED = new PublishedVersion(
      BindingSamples.PROCESS, true, Set.of("Em análise", "Aprovado"),
      List.of());
  private static final MilestoneColumn REVIEWING = new MilestoneColumn(
      "Em análise", DOING);

  private static Column column(ColumnId id, int order) {
    Position position = Position.first();
    for (int step = 0; step < order; step++) {
      position = Position.after(position).orElseThrow();
    }
    return new Column(id, BOARD, id.value(), position, Optional.empty(), false,
        false, 0, Optional.empty(), new Revision(1));
  }

  private static BindingActivation activation(
      List<BoardBindingVersion> current, Optional<PublishedVersion> published) {
    return new BindingActivation(BOARD_READ, COLUMNS, Set.of(ORDER),
        new BoardBindings(current), published);
  }

  private static List<FieldRefusal> refusedFields(BindingActivation activation,
      BindingTerms terms) {
    BoardError error = assertThrows(BoardError.class,
        () -> activation.activate(BindingSamples.REVIEW, terms, BY));
    assertEquals(BoardError.Code.BINDING_INVALID, error.code());
    return error.fields();
  }

  private static BindingTerms withGuards(List<ColumnId> guarded) {
    return new BindingTerms(
        new BindingTrigger.ByColumn(TODO, CardTypeMatch.any()),
        BindingSamples.PROCESS,
        List.of(), guarded, ManualColumnChanges.BLOCKED);
  }

  @Test
  void activatesTheFirstVersionOfTheBindingWithItsFact() {
    BindingTerms terms = BindingSamples.terms(TODO, REVIEWING);

    Change<BoardBindingVersion> change = activation(List.of(),
        Optional.of(PUBLISHED)).activate(BindingSamples.REVIEW, terms, BY);

    assertEquals(new BoardBindingVersion(BOARD, BindingSamples.REVIEW, 1,
        terms, "p-ana", AT), change.state());
    assertEquals(List.of(new BindingActivated(
        new Occurrence("w-1", "b-1/contract-review", "p-ana", AT.toString()),
        "b-1", "contract-review", 1, "proc-contratos", 5, "column")),
        change.facts());
    assertEquals("binding.activated.v1", change.facts().get(0).type());
  }

  @Test
  void writesTheNextVersionWhenTheTermsChange() {
    BoardBindingVersion inUse = BindingSamples.version(BOARD,
        BindingSamples.REVIEW, 2, BindingSamples.terms(TODO));

    Change<BoardBindingVersion> change = activation(List.of(inUse),
        Optional.of(PUBLISHED)).activate(BindingSamples.REVIEW,
            BindingSamples.terms(TODO, REVIEWING), BY);

    assertEquals(3, change.state().version());
  }

  @Test
  void keepsTheVersionInUseWhenTheTermsAreTheSame() {
    BoardBindingVersion inUse = BindingSamples.version(BOARD,
        BindingSamples.REVIEW, 2, BindingSamples.terms(TODO, REVIEWING));

    Change<BoardBindingVersion> change = activation(List.of(inUse),
        Optional.of(PUBLISHED)).activate(BindingSamples.REVIEW,
            BindingSamples.terms(TODO, REVIEWING), BY);

    assertTrue(change.isEmpty());
    assertSame(inUse, change.state());
  }

  @Test
  void writesTheVersionAfterTheRemovedOneEvenWithTheSameTerms() {
    BindingTerms terms = BindingSamples.terms(TODO, REVIEWING);
    BoardBindingVersion removed = BindingSamples.removed(BOARD,
        BindingSamples.REVIEW, 4, terms);

    Change<BoardBindingVersion> change = new BindingActivation(BOARD_READ,
        COLUMNS, Set.of(ORDER), BoardBindings.none(), Optional.of(PUBLISHED),
        Optional.of(removed), List.of()).activate(BindingSamples.REVIEW,
            terms, BY);

    assertEquals(5, change.state().version());
    assertTrue(change.state().active());
  }

  @Test
  void refusesATriggerColumnOutsideTheBoardOrTheDoneColumn() {
    BindingActivation activation = activation(List.of(),
        Optional.of(PUBLISHED));

    assertEquals(
        List.of(new FieldRefusal("triggerColumnId",
            "A coluna de início precisa ser do quadro.")),
        refusedFields(activation, BindingSamples.terms(GONE)));
    assertEquals(
        List.of(new FieldRefusal("triggerColumnId",
            "A coluna de início não pode ser a de conclusão do quadro.")),
        refusedFields(activation, BindingSamples.terms(DONE)));
  }

  @Test
  void refusesACardTypeOutsideTheCatalog() {
    BindingTerms terms = BindingSamples.terms(new BindingTrigger.ByColumn(TODO,
        CardTypeMatch.of(new CardTypeId("t-outro"))));

    assertEquals(
        List.of(new FieldRefusal("cardTypeId",
            "O tipo de cartão precisa ser do catálogo do quadro.")),
        refusedFields(activation(List.of(), Optional.of(PUBLISHED)), terms));
  }

  @Test
  void refusesTheTriggerThatAnotherBindingAlreadyUses() {
    BoardBindingVersion other = BindingSamples.version(BOARD,
        new BindingKey("outro"), 1, BindingSamples.terms(TODO));

    assertEquals(
        List.of(new FieldRefusal("triggerColumnId", "O vínculo outro já"
            + " inicia um processo quando um cartão desse tipo entra nesta"
            + " coluna.")),
        refusedFields(activation(List.of(other), Optional.of(PUBLISHED)),
            BindingSamples.terms(TODO)));
  }

  @Test
  void acceptsTheSameColumnForAnotherCardType() {
    BoardBindingVersion other = BindingSamples.version(BOARD,
        new BindingKey("outro"), 1, BindingSamples.terms(TODO));
    BindingTerms orders = BindingSamples
        .terms(new BindingTrigger.ByColumn(TODO, CardTypeMatch.of(ORDER)));

    Change<BoardBindingVersion> change = activation(List.of(other),
        Optional.of(PUBLISHED)).activate(BindingSamples.REVIEW, orders, BY);

    assertEquals(1, change.state().version());
  }

  @Test
  void refusesAVersionThatIsNotPublishedAndChecksOnlyTheMilestoneColumns() {
    BindingTerms terms = BindingSamples.terms(TODO,
        new MilestoneColumn("Qualquer", GONE));

    assertEquals(List.of(
        new FieldRefusal("processVersion",
            "A versão 5 do processo não está publicada."),
        new FieldRefusal("milestones[0].columnId",
            "A coluna do marco Qualquer precisa ser do quadro.")),
        refusedFields(activation(List.of(), Optional.empty()), terms));
  }

  @Test
  void refusesADeactivatedVersionAndAnUnknownMilestone() {
    PublishedVersion deactivated = new PublishedVersion(
        BindingSamples.PROCESS, false, Set.of("Aprovado"), List.of());
    BindingTerms terms = BindingSamples.terms(TODO,
        new MilestoneColumn("Aprovado", DONE), REVIEWING);

    assertEquals(List.of(
        new FieldRefusal("processVersion", "A versão 5 do processo foi"
            + " desativada e não aceita novos inícios."),
        new FieldRefusal("milestones[1].milestone",
            "O marco Em análise não existe na versão do processo.")),
        refusedFields(activation(List.of(), Optional.of(deactivated)), terms));
  }

  @Test
  void refusesAGuardedColumnOutsideTheBoardOrThatStartsTheRun() {
    assertEquals(List.of(
        new FieldRefusal("guardedColumnIds[0]",
            "A coluna protegida precisa ser do quadro."),
        new FieldRefusal("guardedColumnIds[1]", "A coluna de início não é"
            + " protegida: é nela que a pessoa põe o cartão.")),
        refusedFields(activation(List.of(), Optional.of(PUBLISHED)),
            withGuards(List.of(GONE, TODO))));
  }

  @Test
  void acceptsTheGuardedColumnsOfTheBoard() {
    Change<BoardBindingVersion> change = activation(List.of(),
        Optional.of(PUBLISHED)).activate(BindingSamples.REVIEW,
            withGuards(List.of(DOING, DONE)), BY);

    assertEquals(List.of(DOING, DONE), change.state().terms().guarded());
  }
}
