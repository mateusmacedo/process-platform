package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.CardFact.RelationAdded;
import dev.processplatform.board.core.domain.model.CardFact.RelationRef;
import dev.processplatform.board.core.domain.model.CardFact.RelationRemoved;

/**
 * As relações entre cartões de quadros diferentes: "Notebook" (card-1, QD-1)
 * no quadro "Compras" e "Admissão" (card-2, PES-3) no quadro "Pessoas".
 */
class CardRelationsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId PURCHASES = new BoardId("b-compras");
  private static final BoardId PEOPLE = new BoardId("b-pessoas");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final Instant NOW = Instant.parse("2026-12-06T12:00:00Z");
  private static final Authorship BY = new Authorship(WORKSPACE,
      Actor.of(new PersonId("p-ana")), NOW);
  private static final Board PURCHASES_BOARD = board(PURCHASES, "Compras",
      CodePrefix.standard());
  private static final Board PEOPLE_BOARD = board(PEOPLE, "Pessoas",
      new CodePrefix("PES"));
  private static final RelationRef NOTEBOOK_REF = new RelationRef("card-1",
      "QD-1", "Notebook", "b-compras", "Compras");
  private static final RelationRef HIRING_REF = new RelationRef("card-2",
      "PES-3", "Admissão", "b-pessoas", "Pessoas");

  private static Board board(BoardId id, String name, CodePrefix prefix) {
    return new Board(id, WORKSPACE, name, prefix, BoardRules.none(),
        Optional.empty(), BoardLabels.none(), 10, 9, new Revision(1));
  }

  private static Occurrence at(String cardId) {
    return new Occurrence("w-1", cardId, "p-ana", NOW.toString());
  }

  private static Card card(String id, BoardId board, long number, String title,
      List<CardId> relations) {
    return new Card(new CardId(id), board, TODO, number, Position.first(),
        title, "", Optional.empty(), CardFieldValues.none(), List.of(),
        Optional.empty(), Checklist.none(), Optional.empty(), Optional.empty(),
        List.of(), relations, ChildCounts.none(), 0, Optional.empty(),
        new Revision(1));
  }

  private static Card notebook(CardId... relations) {
    return card("card-1", PURCHASES, 1, "Notebook", List.of(relations));
  }

  private static Card hiring(CardId... relations) {
    return card("card-2", PEOPLE, 3, "Admissão", List.of(relations));
  }

  private static Card archived(Card card) {
    return CardArchiving.archiveWith(card, card, BY).state();
  }

  @Test
  void relatesTheCardWithTheCodeTitleAndBoardOfTheOtherInTheFact() {
    Change<Card> related = RelationChange.relateTo(notebook(), hiring(),
        PEOPLE_BOARD, BY);

    assertEquals(List.of(new CardId("card-2")), related.state().relations());
    assertEquals(List.of(new RelationAdded(at("card-1"), HIRING_REF)),
        related.facts());
  }

  @Test
  void keepsARelationThatIsAlreadyThereWithoutAFact() {
    Card notebook = notebook(new CardId("card-2"));

    Change<Card> related = RelationChange.relateTo(notebook, hiring(),
        PEOPLE_BOARD, BY);

    assertTrue(related.isEmpty());
    assertEquals(notebook, related.state());
  }

  @Test
  void refusesTheCardItselfAndACardOfTheSameBoard() {
    Card notebook = notebook();
    Card mouse = card("card-3", PURCHASES, 2, "Mouse", List.of());

    BoardError itself = assertThrows(BoardError.class,
        () -> RelationChange.relateTo(notebook, notebook, PURCHASES_BOARD, BY));
    BoardError sameBoard = assertThrows(BoardError.class,
        () -> RelationChange.relateTo(notebook, mouse, PURCHASES_BOARD, BY));

    assertEquals(Code.INVALID_INPUT, itself.code());
    assertEquals(Code.INVALID_INPUT, sameBoard.code());
  }

  @Test
  void refusesAnArchivedCardOnEitherEnd() {
    Card notebook = notebook();
    Card archivedHiring = archived(hiring());
    BoardError otherArchived = assertThrows(BoardError.class,
        () -> RelationChange.relateTo(notebook, archivedHiring, PEOPLE_BOARD,
            BY));
    Card archivedNotebook = archived(notebook());
    Card hiring = hiring();
    BoardError selfArchived = assertThrows(BoardError.class,
        () -> RelationChange.relateTo(archivedNotebook, hiring, PEOPLE_BOARD,
            BY));

    assertEquals(Code.CONFLICT, otherArchived.code());
    assertTrue(otherArchived.getMessage().contains("Admissão"));
    assertEquals(Code.CONFLICT, selfArchived.code());
  }

  @Test
  void refusesTheRelationPastTheLimitWithTheTitleOfTheFullCard() {
    List<CardId> full = new ArrayList<>();
    for (int index = 0; index < RelationChange.RELATIONS_MAX; index++) {
      full.add(new CardId("card-x" + index));
    }
    Card crowded = card("card-1", PURCHASES, 1, "Notebook", full);

    Card hiring = hiring();
    BoardError error = assertThrows(BoardError.class,
        () -> RelationChange.relateTo(crowded, hiring, PEOPLE_BOARD, BY));

    assertEquals(Code.CONFLICT, error.code());
    assertTrue(error.getMessage().contains("Notebook"));
  }

  @Test
  void removesTheRelationWithTheOtherCardInTheFact() {
    Change<Card> unrelated = RelationChange.unrelateFrom(
        hiring(new CardId("card-1")), notebook(), PURCHASES_BOARD, BY);

    assertEquals(List.of(), unrelated.state().relations());
    assertEquals(List.of(new RelationRemoved(at("card-2"), NOTEBOOK_REF)),
        unrelated.facts());
  }

  @Test
  void removesTheRelationOfAnArchivedCard() {
    Card archivedHiring = archived(hiring(new CardId("card-1")));

    Change<Card> unrelated = RelationChange.unrelateFrom(archivedHiring,
        notebook(),
        PURCHASES_BOARD, BY);

    assertEquals(List.of(), unrelated.state().relations());
    assertEquals(1, unrelated.facts().size());
  }

  @Test
  void leavesTheCardAsItIsWhenTheRelationIsNotThere() {
    Card notebook = notebook();

    Change<Card> unrelated = RelationChange.unrelateFrom(notebook, hiring(),
        PEOPLE_BOARD,
        BY);

    assertTrue(unrelated.isEmpty());
    assertEquals(notebook, unrelated.state());
  }

  @Test
  void linksBothEndsEachWithItsOwnFact() {
    RelationChange link = RelationChange.link(notebook(), PURCHASES_BOARD,
        hiring(), PEOPLE_BOARD, BY);

    assertEquals(List.of(new CardId("card-2")),
        link.card().state().relations());
    assertEquals(List.of(new CardId("card-1")),
        link.other().state().relations());
    assertEquals(List.of(new RelationAdded(at("card-1"), HIRING_REF),
        new RelationAdded(at("card-2"), NOTEBOOK_REF)), link.facts());
  }

  @Test
  void unlinksBothEndsAndLeavesNothingWhenNeitherHasTheRelation() {
    RelationChange unlink = RelationChange.unlink(
        notebook(new CardId("card-2")), PURCHASES_BOARD,
        hiring(new CardId("card-1")), PEOPLE_BOARD, BY);
    RelationChange none = RelationChange.unlink(notebook(), PURCHASES_BOARD,
        hiring(), PEOPLE_BOARD, BY);

    assertEquals(List.of(new RelationRemoved(at("card-1"), HIRING_REF),
        new RelationRemoved(at("card-2"), NOTEBOOK_REF)), unlink.facts());
    assertTrue(none.isEmpty());
    assertTrue(RelationChange.none(notebook()).isEmpty());
  }

  @Test
  void writesTheEndThatLostItsRelationEvenWhenTheOtherStillHasIt() {
    RelationChange link = RelationChange.link(notebook(new CardId("card-2")),
        PURCHASES_BOARD, hiring(), PEOPLE_BOARD, BY);

    assertTrue(link.card().isEmpty());
    assertFalse(link.isEmpty());
    assertEquals(List.of(new RelationAdded(at("card-2"), NOTEBOOK_REF)),
        link.facts());
  }

  @Test
  void refusesARepeatedRelationOrARelationWithItself() {
    CardId self = new CardId("card-1");
    CardId other = new CardId("card-2");
    List<CardId> itself = List.of(self);
    List<CardId> repeated = List.of(other, other);

    assertThrows(IllegalArgumentException.class,
        () -> card("card-1", PURCHASES, 1, "Notebook", itself));
    assertThrows(IllegalArgumentException.class,
        () -> card("card-1", PURCHASES, 1, "Notebook", repeated));
  }

  @Test
  void leavesTheRelationsInTheOriginalWhenCopied() {
    Card notebook = notebook(new CardId("card-2"));

    Card copy = new CardCopying(BoardLabels.none(), CodePrefix.standard(), BY)
        .copy(notebook, new CardId("card-9"), 9, Position.first(),
            Optional.empty(), true)
        .state();

    assertEquals(List.of(), copy.relations());
    assertEquals(List.of(new CardId("card-2")), notebook.relations());
  }

  @Test
  void keepsTheRelationsWhileArchivedAndAfterRestored() {
    Card notebook = notebook(new CardId("card-2"));
    Card archived = archived(notebook);

    Card restored = CardArchiving
        .restoreWith(archived, archived, TODO, Position.first(),
            BoardLabels.none(), BY)
        .state();

    assertEquals(List.of(new CardId("card-2")), archived.relations());
    assertEquals(List.of(new CardId("card-2")), restored.relations());
  }
}
