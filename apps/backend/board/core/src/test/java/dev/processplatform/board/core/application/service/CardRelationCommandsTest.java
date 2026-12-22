package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.OTHER_WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardArchiving;
import dev.processplatform.board.core.domain.model.CardFact.RelationAdded;
import dev.processplatform.board.core.domain.model.CardFact.RelationRef;
import dev.processplatform.board.core.domain.model.CardFact.RelationRemoved;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.ChildCounts;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;

/**
 * Relacionar, desfazer e ler as relações: "Notebook" (card-1, QD-1) no
 * quadro "Compras" e "Admissão" (card-2, PES-3) no quadro "Pessoas".
 */
class CardRelationCommandsTest {

  private static final BoardId PEOPLE = new BoardId("b-pessoas");
  private static final BoardId GONE_BOARD = new BoardId("b-sumiu");
  private static final CardId NOTEBOOK = new CardId("card-1");
  private static final CardId HIRING = new CardId("card-2");
  private static final CardId MOUSE = new CardId("card-3");
  private static final CardId GONE = new CardId("card-x");
  private static final RelationRef NOTEBOOK_REF = new RelationRef("card-1",
      "QD-1", "Notebook", "b-compras", "Compras");
  private static final RelationRef HIRING_REF = new RelationRef("card-2",
      "PES-3", "Admissão", "b-pessoas", "Pessoas");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final AddCardRelation addCardRelation = new AddCardRelation(
      purchases.grants, purchases.boards, purchases.cards, CLOCK);
  private final RemoveCardRelation removeCardRelation = new RemoveCardRelation(
      purchases.grants, purchases.boards, purchases.cards, CLOCK);
  private final ListCardRelations listCardRelations = new ListCardRelations(
      purchases.grants, purchases.boards, purchases.cards);

  @BeforeEach
  void storeTheCardsOfTwoBoards() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE,
        BoardPermission.READ);
    purchases.boards.put(new Board(PEOPLE, WORKSPACE, "Pessoas",
        new CodePrefix("PES"), BoardRules.none(), Optional.empty(),
        BoardLabels.none(), 4, 3, SAVED));
    store(WORKSPACE, NOTEBOOK, PurchasesBoard.ID, 1, "Notebook");
    store(WORKSPACE, HIRING, PEOPLE, 3, "Admissão");
    store(WORKSPACE, MOUSE, PurchasesBoard.ID, 2, "Mouse");
  }

  private void store(WorkspaceId workspace, CardId id, BoardId board,
      long number, String title, CardId... relations) {
    purchases.cards.put(workspace, new Card(id, board, TODO, number,
        Position.first(), title, "", Optional.empty(), CardFieldValues.none(),
        List.of(), Optional.empty(), Checklist.none(), Optional.empty(),
        Optional.empty(), List.of(), List.of(relations), ChildCounts.none(), 0,
        Optional.empty(), SAVED));
  }

  private void archive(CardId id) {
    Card card = purchases.cards.get(WORKSPACE, id);
    Authorship by = new Authorship(WORKSPACE, Actor.system(),
        PurchasesBoard.NOW);
    purchases.cards.put(WORKSPACE,
        CardArchiving.archiveWith(card, card, by).state());
  }

  private static CardTarget target(CardId card) {
    return new CardTarget(WORKSPACE, card, Optional.empty(), REQUEST);
  }

  private CardView relate(CardId card, CardId related) {
    return await(addCardRelation
        .execute(new AddCardRelation.Command(target(card), related)));
  }

  private CardView unrelate(CardId card, CardId related) {
    return await(removeCardRelation
        .execute(new RemoveCardRelation.Command(target(card), related)));
  }

  private List<RelatedCard> relationsOf(CardId card) {
    return await(listCardRelations
        .execute(new ListCardRelations.Command(WORKSPACE, card)));
  }

  @Test
  void relatesBothEndsInOneWriteWithAFactInEach() {
    CardView view = relate(NOTEBOOK, HIRING);

    assertEquals(List.of(HIRING), view.card().relations());
    assertEquals(SAVED.next(), view.card().revision());
    Card hiring = purchases.cards.get(WORKSPACE, HIRING);
    assertEquals(List.of(NOTEBOOK), hiring.relations());
    assertEquals(SAVED.next(), hiring.revision());
    assertEquals(1, purchases.cards.saves());
    assertEquals(List.of(new RelationAdded(occurrence("card-1"), HIRING_REF),
        new RelationAdded(occurrence("card-2"), NOTEBOOK_REF)),
        purchases.log.facts());
  }

  @Test
  void keepsARelationThatIsAlreadyThereWithoutWriting() {
    relate(NOTEBOOK, HIRING);

    CardView view = relate(NOTEBOOK, HIRING);

    assertEquals(SAVED.next(), view.card().revision());
    assertEquals(1, purchases.cards.saves());
  }

  @Test
  void refusesTheCardItselfACardOfTheSameBoardAndAMissingCard() {
    store(OTHER_WORKSPACE, new CardId("card-7"), PEOPLE, 7, "Outro espaço");

    assertFails(Code.INVALID_INPUT, addCardRelation
        .execute(new AddCardRelation.Command(target(NOTEBOOK), NOTEBOOK)));
    assertFails(Code.INVALID_INPUT, addCardRelation
        .execute(new AddCardRelation.Command(target(NOTEBOOK), MOUSE)));
    assertFails(Code.INVALID_INPUT, addCardRelation
        .execute(new AddCardRelation.Command(target(NOTEBOOK), GONE)));
    assertFails(Code.INVALID_INPUT, addCardRelation.execute(
        new AddCardRelation.Command(target(NOTEBOOK), new CardId("card-7"))));
    assertEquals(0, purchases.cards.saves());
  }

  @Test
  void refusesAnArchivedCardOnEitherEnd() {
    archive(HIRING);

    assertFails(Code.CONFLICT, addCardRelation
        .execute(new AddCardRelation.Command(target(NOTEBOOK), HIRING)));
    assertFails(Code.CONFLICT, addCardRelation
        .execute(new AddCardRelation.Command(target(HIRING), NOTEBOOK)));
  }

  @Test
  void refusesWithoutTheUpdatePermission() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    assertFails(Code.FORBIDDEN, addCardRelation
        .execute(new AddCardRelation.Command(target(NOTEBOOK), HIRING)));
    assertFails(Code.FORBIDDEN, removeCardRelation
        .execute(new RemoveCardRelation.Command(target(NOTEBOOK), HIRING)));
  }

  @Test
  void refusesAStaleRevisionOfTheCardSent() {
    CardTarget stale = new CardTarget(WORKSPACE, NOTEBOOK,
        Optional.of(new Revision(9)), REQUEST);

    assertFails(Code.PRECONDITION_FAILED, addCardRelation
        .execute(new AddCardRelation.Command(stale, HIRING)));
  }

  @Test
  void triesAgainWhenTheOtherEndChangesBeforeTheWrite() {
    purchases.cards.interfereWithSaves(new Runnable() {
      private boolean touched;

      @Override
      public void run() {
        if (!touched) {
          touched = true;
          purchases.touchCard(HIRING);
        }
      }
    });

    CardView view = relate(NOTEBOOK, HIRING);

    assertEquals(List.of(HIRING), view.card().relations());
    assertEquals(2, purchases.cards.saves());
    assertEquals(new Revision(3),
        purchases.cards.get(WORKSPACE, HIRING).revision());
  }

  @Test
  void answersConflictWhenTheOtherEndKeepsChanging() {
    purchases.cards.interfereWithSaves(() -> purchases.touchCard(HIRING));

    assertFails(Code.CONFLICT, addCardRelation
        .execute(new AddCardRelation.Command(target(NOTEBOOK), HIRING)));
    assertTrue(purchases.cards.get(WORKSPACE, NOTEBOOK).relations().isEmpty());
    assertEquals(3, purchases.cards.saves());
  }

  @Test
  void removesTheRelationFromBothEnds() {
    relate(NOTEBOOK, HIRING);

    CardView view = unrelate(HIRING, NOTEBOOK);

    assertEquals(List.of(), view.card().relations());
    assertEquals(List.of(),
        purchases.cards.get(WORKSPACE, NOTEBOOK).relations());
    assertEquals(List.of(
        new RelationRemoved(occurrence("card-2"), NOTEBOOK_REF),
        new RelationRemoved(occurrence("card-1"), HIRING_REF)),
        purchases.log.facts().subList(2, 4));
  }

  @Test
  void removesTheRelationWithAnArchivedCard() {
    relate(NOTEBOOK, HIRING);
    archive(HIRING);

    unrelate(NOTEBOOK, HIRING);

    assertEquals(List.of(),
        purchases.cards.get(WORKSPACE, HIRING).relations());
    assertTrue(purchases.cards.get(WORKSPACE, HIRING).isArchived());
  }

  @Test
  void leavesTheCardAsItIsWhenTheRelationIsNotThere() {
    CardView view = unrelate(NOTEBOOK, GONE);

    assertEquals(SAVED, view.card().revision());
    assertEquals(0, purchases.cards.saves());
    assertEquals(List.of(), purchases.log.facts());
  }

  @Test
  void listsTheOtherEndsAsTheyAreNowInTheOrderTheyCameIn() {
    purchases.boards.put(new Board(new BoardId("b-ti"), WORKSPACE, "TI",
        new CodePrefix("TI"), BoardRules.none(), Optional.empty(),
        BoardLabels.none(), 2, 1, SAVED));
    store(WORKSPACE, new CardId("card-4"), new BoardId("b-ti"), 1, "Acesso");
    relate(NOTEBOOK, new CardId("card-4"));
    relate(NOTEBOOK, HIRING);
    archive(HIRING);

    List<RelatedCard> related = relationsOf(NOTEBOOK);

    assertEquals(List.of("TI-1", "PES-3"),
        related.stream().map(RelatedCard::code).toList());
    RelatedCard hiring = related.get(1);
    assertEquals(HIRING, hiring.id());
    assertEquals("Admissão", hiring.title());
    assertEquals("Pessoas", hiring.board().name());
    assertTrue(hiring.archived());
    assertFalse(related.get(0).archived());
  }

  @Test
  void listsNothingForACardWithoutRelations() {
    assertEquals(List.of(), relationsOf(NOTEBOOK));
  }

  @Test
  void skipsTheEndsWhoseCardOrBoardAreGone() {
    store(WORKSPACE, new CardId("card-5"), GONE_BOARD, 1, "Sem quadro");
    store(WORKSPACE, NOTEBOOK, PurchasesBoard.ID, 1, "Notebook", GONE,
        new CardId("card-5"), HIRING);

    List<RelatedCard> related = relationsOf(NOTEBOOK);

    assertEquals(List.of(HIRING),
        related.stream().map(RelatedCard::id).toList());
  }

  @Test
  void listsNothingWhenEveryEndIsGone() {
    store(WORKSPACE, NOTEBOOK, PurchasesBoard.ID, 1, "Notebook", GONE);

    assertEquals(List.of(), relationsOf(NOTEBOOK));
  }

  @Test
  void refusesTheListWithoutTheReadPermissionOrForAMissingCard() {
    assertFails(Code.NOT_FOUND, listCardRelations
        .execute(new ListCardRelations.Command(WORKSPACE, GONE)));
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    assertFails(Code.FORBIDDEN, listCardRelations
        .execute(new ListCardRelations.Command(WORKSPACE, NOTEBOOK)));
  }
}
