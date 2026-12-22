package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.CardFact.CardArchived;
import dev.processplatform.board.core.domain.model.CardFact.CardCopied;
import dev.processplatform.board.core.domain.model.CardFact.CardCreated;
import dev.processplatform.board.core.domain.model.CardFact.CardRef;
import dev.processplatform.board.core.domain.model.CardFact.CardRestored;

/** O arquivamento, a restauração e a cópia de um cartão. */
class CardArchiveTest {

  private static final BoardId BOARD = new BoardId("b-1");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");
  private static final Authorship BY = new Authorship(new WorkspaceId("w-1"),
      Actor.of(new PersonId("p-ana")), NOW);
  private static final LabelId URGENT = new LabelId("l-urgente");
  private static final LabelId GONE = new LabelId("l-sumiu");
  private static final BoardLabels CATALOG = new BoardLabels(
      List.of(new Label(URGENT, "Urgente", Color.DANGER)));

  private static Occurrence at(String cardId) {
    return new Occurrence("w-1", cardId, "p-ana", "2026-12-05T12:00:00Z");
  }

  private static CardCopying copying() {
    return new CardCopying(CATALOG, CodePrefix.standard(), BY);
  }

  private static Card card(String id, String title) {
    return new Card(new CardId(id), BOARD, TODO, 3, Position.first(), title,
        "Detalhes", Optional.of(new CardTypeId("t-1")),
        new CardFieldValues(Map.of("Valor", "10")),
        List.of(URGENT, GONE),
        Optional.of(new CardDue(LocalDate.parse("2026-12-20"), true)),
        new Checklist(List.of(
            new ChecklistItem(new ChecklistItemId("i-1"), "Caixas", false))),
        Optional.of(new PersonId("p-bia")), Optional.of(new CardId("card-9")),
        List.of(new CardId("card-8")), ChildCounts.none().entered(TODO), 2,
        new Revision(4));
  }

  private static Card archived(String id, String title, String root) {
    return CardArchiving.archiveWith(card(id, title), card(root, "Raiz"), BY)
        .state();
  }

  @Test
  void archivesTheCardItselfKeepingWhereItWas() {
    Card move = card("card-1", "Mudança");

    Change<Card> change = CardArchiving.archiveWith(move, move, BY);

    assertEquals(Optional.of(new Archival(NOW, move.id())),
        change.state().archival());
    assertEquals(TODO, change.state().column());
    assertEquals(move.position(), change.state().position());
    assertEquals(List.of(new CardArchived(at("card-1"), "c-todo", null)),
        change.facts());
  }

  @Test
  void archivesADescendantWithTheRootInTheFact() {
    Card root = card("card-1", "Mudança");

    Change<Card> change = CardArchiving.archiveWith(card("card-2", "Caixas"),
        root, BY);

    assertEquals(new CardId("card-1"),
        change.state().archival().orElseThrow().root());
    assertEquals(List.of(new CardArchived(at("card-2"), "c-todo",
        new CardRef("card-1", "Mudança"))), change.facts());
  }

  @Test
  void refusesToArchiveOrChangeAnArchivedCard() {
    Card gone = archived("card-1", "Mudança", "card-1");

    BoardError archiving = assertThrows(BoardError.class,
        () -> CardArchiving.archiveWith(gone, gone, BY));
    BoardError changing = assertThrows(BoardError.class, gone::requireLive);

    assertEquals(Code.CONFLICT, archiving.code());
    assertEquals("O cartão Mudança está arquivado: restaure-o antes de"
        + " mudá-lo.", changing.getMessage());
  }

  @Test
  void restoresOnlyTheCardThatWasArchived() {
    Card live = card("card-1", "Mudança");
    Card carried = archived("card-2", "Caixas", "card-1");

    BoardError notArchived = assertThrows(BoardError.class,
        () -> CardArchiving.requireRestorable(live));
    BoardError withAnother = assertThrows(BoardError.class,
        () -> CardArchiving.requireRestorable(carried));

    assertEquals("O cartão Mudança não está arquivado.",
        notArchived.getMessage());
    assertEquals(Code.CONFLICT, withAnother.code());
    CardArchiving.requireRestorable(archived("card-1", "Mudança", "card-1"));
  }

  @Test
  void restoresTheCardWithoutTheLabelsTheCatalogLost() {
    Card gone = archived("card-1", "Mudança", "card-1");
    Position end = Position.after(Position.first()).orElseThrow();

    Change<Card> change = CardArchiving.restoreWith(gone, gone, DOING, end,
        CATALOG, BY);

    assertFalse(change.state().isArchived());
    assertEquals(DOING, change.state().column());
    assertEquals(end, change.state().position());
    assertEquals(List.of(URGENT), change.state().labels());
    assertEquals(List.of(new CardRestored(at("card-1"), "c-doing", null)),
        change.facts());
  }

  @Test
  void restoresADescendantWithTheRootInTheFact() {
    Card root = archived("card-1", "Mudança", "card-1");
    Card carried = archived("card-2", "Caixas", "card-1");

    Change<Card> change = CardArchiving.restoreWith(carried, root, TODO,
        Position.first(),
        CATALOG, BY);

    assertEquals(List.of(new CardRestored(at("card-2"), "c-todo",
        new CardRef("card-1", "Mudança"))), change.facts());
  }

  @Test
  void refusesToRestoreACardThatIsNotArchived() {
    Card live = card("card-1", "Mudança");
    Position first = Position.first();

    assertThrows(IllegalStateException.class,
        () -> CardArchiving.restoreWith(live, live, TODO, first, CATALOG, BY));
  }

  @Test
  void copiesTheContentButNotTheLinksOfTheCard() {
    Card original = card("card-1", "Mudança");

    Change<Card> change = copying().copy(original, new CardId("card-7"), 12,
        Position.first(), Optional.of(new CardId("card-6")), false);

    Card copy = change.state();
    assertEquals("Mudança", copy.title());
    assertEquals("Detalhes", copy.description());
    assertEquals(original.type(), copy.type());
    assertEquals(original.fields(), copy.fields());
    assertEquals(List.of(URGENT), copy.labels());
    assertEquals(original.due(), copy.due());
    assertEquals(original.checklist(), copy.checklist());
    assertEquals(original.assignee(), copy.assignee());
    assertEquals(Optional.of(new CardId("card-6")), copy.parent());
    assertEquals(List.of(), copy.blockers());
    assertEquals(ChildCounts.none(), copy.children());
    assertEquals(0, copy.attachments());
    assertEquals(Revision.unsaved(), copy.revision());
    assertEquals(List.of(
        new CardCreated(at("card-7"), "b-1", "c-todo", 12, "Mudança"),
        new CardCopied(at("card-7"), new CardRef("card-1", "Mudança"),
            "QD-3")),
        change.facts());
  }

  @Test
  void marksTheRootCopyAndCutsALongTitleToFit() {
    String longTitle = "x".repeat(Card.TITLE_MAX_LENGTH);

    Card marked = copying().copy(card("card-1", "Mudança"),
        new CardId("card-7"), 12, Position.first(), Optional.empty(), true)
        .state();
    Card cut = copying().copy(card("card-2", longTitle), new CardId("card-8"),
        13, Position.first(), Optional.empty(), true).state();

    assertEquals("Mudança (cópia)", marked.title());
    assertEquals(Card.TITLE_MAX_LENGTH, cut.title().length());
    assertTrue(cut.title().endsWith(CardCopying.COPY_MARK));
  }

  @Test
  void refusesAnArchivedParentOrBlocker() {
    Card live = new Card(new CardId("card-2"), BOARD, TODO, 4,
        Position.first(), "Caixas", "", Optional.empty(),
        CardFieldValues.none(), List.of(), Optional.empty(), Checklist.none(),
        Optional.empty(), Optional.empty(), 0, new Revision(1));
    Card gone = archived("card-1", "Mudança", "card-1");

    BoardError parent = assertThrows(BoardError.class,
        () -> CardNesting.nestUnder(live, gone, Optional.empty(), BY));
    BoardError blocker = assertThrows(BoardError.class,
        () -> CardBlocking.addBlocker(live, gone, BY));

    assertEquals("O cartão Mudança está arquivado e não pode ser pai de outro"
        + " cartão.", parent.getMessage());
    assertEquals("O cartão Mudança está arquivado e não pode bloquear outro"
        + " cartão.", blocker.getMessage());
  }
}
