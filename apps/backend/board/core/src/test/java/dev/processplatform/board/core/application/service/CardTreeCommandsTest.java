package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ORDER;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static dev.processplatform.board.core.application.service.PurchasesBoard.orderType;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Archival;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BindingTrigger;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFact.CardArchived;
import dev.processplatform.board.core.domain.model.CardFact.CardCopied;
import dev.processplatform.board.core.domain.model.CardFact.CardCreated;
import dev.processplatform.board.core.domain.model.CardFact.CardParentChanged;
import dev.processplatform.board.core.domain.model.CardFact.CardRef;
import dev.processplatform.board.core.domain.model.CardFact.CardRestored;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.CardTypeMatch;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.ChecklistItemId;
import dev.processplatform.board.core.domain.model.ChildCounts;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnGuard;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.ManualColumnChanges;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;

/**
 * Arquivar, restaurar e copiar o cartão com os descendentes, e a lista do
 * arquivo. A árvore: o pai "Casa" em A fazer, com o filho "Mudança", que tem
 * "Caixas" em Fazendo e "Fita" em A fazer.
 */
class CardTreeCommandsTest {

  private static final CardId HOUSE = new CardId("card-1");
  private static final CardId MOVE = new CardId("card-2");
  private static final CardId BOXES = new CardId("card-3");
  private static final CardId TAPE = new CardId("card-4");
  private static final Position FIRST = Position.first();
  private static final Position SECOND = Position.after(FIRST).orElseThrow();
  private static final Position THIRD = Position.after(SECOND).orElseThrow();

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final Deque<CardId> fresh = new ArrayDeque<>(List.of(
      new CardId("copy-1"), new CardId("copy-2"), new CardId("copy-3"),
      new CardId("copy-4"), new CardId("copy-5"), new CardId("copy-6")));
  private final ArchiveCard archiveCard = new ArchiveCard(purchases.grants,
      purchases.boards, purchases.columns, purchases.cards, CLOCK);
  private final RestoreCard restoreCard = new RestoreCard(purchases.grants,
      purchases.boards, purchases.columns, purchases.cards, CLOCK);
  private final CopyCard copyCard = new CopyCard(purchases.grants,
      purchases.boards, purchases.columns, purchases.cards, purchases.bindings,
      fresh::removeFirst,
      CLOCK);
  private final ListArchivedCards listArchivedCards = new ListArchivedCards(
      purchases.grants, purchases.boards, purchases.cards);

  private static Card card(CardId id, ColumnId column, long number,
      Position position, String title, Optional<CardId> parent,
      ChildCounts children) {
    return new Card(id, ID, column, number, position, title, "",
        Optional.empty(), CardFieldValues.none(), List.of(), Optional.empty(),
        Checklist.none(), Optional.empty(), parent, List.of(), children, 0,
        SAVED);
  }

  @BeforeEach
  void storeTheTree() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE,
        BoardPermission.READ);
    purchases.boards.put(PurchasesBoard.stored(4));
    store(card(HOUSE, TODO, 1, FIRST, "Casa", Optional.empty(),
        ChildCounts.none().entered(TODO)));
    store(card(MOVE, TODO, 2, SECOND, "Mudança", Optional.of(HOUSE),
        ChildCounts.none().entered(DOING).entered(TODO)));
    store(card(BOXES, DOING, 3, FIRST, "Caixas", Optional.of(MOVE),
        ChildCounts.none()));
    store(card(TAPE, TODO, 4, THIRD, "Fita", Optional.of(MOVE),
        ChildCounts.none()));
    storeColumn(TODO, "A fazer", FIRST, 3, THIRD);
    storeColumn(DOING, "Fazendo", SECOND, 1, FIRST);
  }

  private void storeColumn(ColumnId id, String name, Position position,
      int occupancy, Position cardsEnd) {
    purchases.columns.put(WORKSPACE, new Column(id, ID, name, position,
        Optional.empty(), false, false, occupancy, Optional.of(cardsEnd),
        SAVED));
  }

  private void store(Card card) {
    purchases.cards.put(WORKSPACE, card);
  }

  private Card stored(CardId id) {
    return purchases.cards.get(WORKSPACE, id);
  }

  private static CardTarget target(CardId card) {
    return new CardTarget(WORKSPACE, card, Optional.empty(), REQUEST);
  }

  private CardView archive(CardId card) {
    return await(archiveCard.execute(new ArchiveCard.Command(target(card))));
  }

  private CardView restore(CardId card) {
    return await(restoreCard.execute(new RestoreCard.Command(target(card))));
  }

  private CardView copy(CardId card) {
    return await(copyCard.execute(new CopyCard.Command(target(card))));
  }

  private List<DomainFact> factsAfter(int written) {
    List<DomainFact> facts = purchases.log.facts();
    return facts.subList(written, facts.size());
  }

  @Test
  void archivesTheCardWithItsDescendants() {
    CardView view = archive(MOVE);

    Archival archival = new Archival(NOW, MOVE);
    assertEquals(Optional.of(archival), view.card().archival());
    assertEquals(Optional.of(archival), stored(BOXES).archival());
    assertEquals(Optional.of(archival), stored(TAPE).archival());
    assertEquals(SAVED.next(), stored(MOVE).revision());
    assertEquals(1, purchases.columns.get(WORKSPACE, TODO).occupancy());
    assertEquals(0, purchases.columns.get(WORKSPACE, DOING).occupancy());
    assertEquals(0, stored(HOUSE).children().total());
    assertEquals(2, stored(MOVE).children().total());
    CardRef root = new CardRef("card-2", "Mudança");
    assertEquals(List.of(new CardArchived(occurrence("card-2"), "c-todo", null),
        new CardArchived(occurrence("card-4"), "c-todo", root),
        new CardArchived(occurrence("card-3"), "c-doing", root)),
        purchases.log.facts());
  }

  @Test
  void refusesToArchiveAnArchivedCardOrAStaleRevision() {
    archive(TAPE);

    assertFails(Code.CONFLICT,
        archiveCard.execute(new ArchiveCard.Command(target(TAPE))));
    assertFails(Code.PRECONDITION_FAILED,
        archiveCard.execute(new ArchiveCard.Command(new CardTarget(WORKSPACE,
            MOVE, Optional.of(new Revision(9)), REQUEST))));
    assertFails(Code.NOT_FOUND, archiveCard
        .execute(new ArchiveCard.Command(target(new CardId("card-x")))));
  }

  @Test
  void refusesATreeLargerThanTheReachBeforeReadingIt() {
    store(card(MOVE, TODO, 2, SECOND, "Mudança", Optional.of(HOUSE),
        new ChildCounts(Map.of(TODO, 25))));

    assertFails(Code.CONFLICT,
        archiveCard.execute(new ArchiveCard.Command(target(MOVE))));
    assertEquals(0, purchases.cards.trees());
  }

  @Test
  void leavesOutACardTheIndexStillListsUnderAnotherParent() {
    CardId stray = new CardId("card-9");
    store(card(stray, TODO, 9, FIRST, "Solto", Optional.of(HOUSE),
        ChildCounts.none()));
    purchases.cards.indexUnder(MOVE, stray);

    archive(MOVE);

    assertFalse(stored(stray).isArchived());
  }

  @Test
  void triesAgainWhenTheTreeChangesWhileWriting() {
    int[] calls = {0};
    purchases.cards.interfereWithTrees(() -> {
      if (calls[0]++ == 0) {
        purchases.touchColumn(TODO);
      }
    });

    archive(MOVE);

    assertEquals(2, purchases.cards.trees());
    assertTrue(stored(MOVE).isArchived());
  }

  @Test
  void listsOnlyTheArchivedRootsOfTheBoard() {
    archive(MOVE);

    ListCards.Page page = await(listArchivedCards
        .execute(new ListArchivedCards.Command(WORKSPACE, ID, null)));

    assertEquals(List.of(MOVE),
        page.cards().stream().map(view -> view.card().id()).toList());
    assertEquals(null, page.nextCursor());
    assertFails(Code.NOT_FOUND, listArchivedCards.execute(
        new ListArchivedCards.Command(WORKSPACE, new BoardId("b-x"), null)));
  }

  @Test
  void restoresTheCardWithItsDescendantsAtTheEndOfTheirColumns() {
    archive(MOVE);
    int written = purchases.log.facts().size();

    CardView view = restore(MOVE);

    assertFalse(view.card().isArchived());
    assertFalse(stored(BOXES).isArchived());
    assertFalse(stored(TAPE).isArchived());
    assertTrue(stored(MOVE).position().compareTo(THIRD) > 0);
    assertTrue(stored(TAPE).position().compareTo(stored(MOVE).position()) > 0);
    assertEquals(3, purchases.columns.get(WORKSPACE, TODO).occupancy());
    assertEquals(1, purchases.columns.get(WORKSPACE, DOING).occupancy());
    assertEquals(1, stored(HOUSE).children().in(TODO));
    CardRef root = new CardRef("card-2", "Mudança");
    assertEquals(List.of(new CardRestored(occurrence("card-2"), "c-todo", null),
        new CardRestored(occurrence("card-4"), "c-todo", root),
        new CardRestored(occurrence("card-3"), "c-doing", root)),
        factsAfter(written));
  }

  @Test
  void refusesToRestoreADescendantOrALiveCard() {
    archive(MOVE);

    assertFails(Code.CONFLICT,
        restoreCard.execute(new RestoreCard.Command(target(BOXES))));
    assertFails(Code.CONFLICT,
        restoreCard.execute(new RestoreCard.Command(target(HOUSE))));
  }

  @Test
  void releasesTheRestoredCardFromAnArchivedParent() {
    archive(MOVE);
    archive(HOUSE);
    int written = purchases.log.facts().size();

    CardView view = restore(MOVE);

    assertEquals(Optional.empty(), view.card().parent());
    assertTrue(stored(HOUSE).isArchived());
    assertEquals(Optional.of(MOVE), stored(TAPE).parent());
    assertEquals(new CardParentChanged(occurrence("card-2"),
        new CardRef("card-1", "Casa"), null), factsAfter(written).get(1));
  }

  @Test
  void copiesTheCardWithItsDescendantsBelowTheOriginals() {
    purchases.cardTypes.put(WORKSPACE, orderType(1));
    store(new Card(BOXES, ID, DOING, 3, FIRST, "Caixas", "",
        Optional.of(ORDER), CardFieldValues.none(), List.of(),
        Optional.empty(), Checklist.none(), Optional.empty(),
        Optional.of(MOVE), 0, SAVED));

    CardView view = copy(MOVE);

    Card rootCopy = view.card();
    assertEquals(new CardId("copy-1"), rootCopy.id());
    assertEquals("Mudança (cópia)", rootCopy.title());
    assertEquals(5, rootCopy.number());
    assertEquals(Optional.of(HOUSE), rootCopy.parent());
    assertTrue(rootCopy.position().compareTo(SECOND) > 0
        && rootCopy.position().compareTo(THIRD) < 0);
    Card tapeCopy = stored(new CardId("copy-2"));
    Card boxesCopy = stored(new CardId("copy-3"));
    assertEquals(Optional.of(rootCopy.id()), tapeCopy.parent());
    assertEquals(Optional.of(ORDER), boxesCopy.type());
    assertEquals(2, purchases.cardTypes.get(WORKSPACE, ORDER).usage());
    assertEquals(2, stored(HOUSE).children().in(TODO));
    assertEquals(8, purchases.boards.get(WORKSPACE, ID).nextNumber());
    assertEquals(7, purchases.boards.get(WORKSPACE, ID).cardCount());
    assertEquals(5, purchases.columns.get(WORKSPACE, TODO).occupancy());
    assertEquals(2, purchases.columns.get(WORKSPACE, DOING).occupancy());
    assertEquals(List.of(
        new CardCreated(occurrence("copy-1"), "b-compras", "c-todo", 5,
            "Mudança (cópia)"),
        new CardCopied(occurrence("copy-1"), new CardRef("card-2", "Mudança"),
            "QD-2")),
        purchases.log.facts().subList(0, 2));
    assertEquals(6, purchases.log.facts().size());
  }

  @Test
  void copiesOnlyTheDescendantsThatAreStillInTheColumns() {
    archive(TAPE);

    copy(MOVE);

    assertEquals(new CardId("copy-2"),
        stored(new CardId("copy-2")).id());
    assertEquals("Caixas", stored(new CardId("copy-2")).title());
    assertEquals(null, stored(new CardId("copy-3")));
  }

  private void guard(CardTypeMatch type, ColumnId column) {
    purchases.bindings.put(WORKSPACE,
        BindingSamples.version(ID, BindingSamples.REVIEW, 2,
            new BindingTerms(new BindingTrigger.ByColumn(TODO, type),
                BindingSamples.PROCESS, List.of(), List.of(column),
                ManualColumnChanges.ALLOWED)));
  }

  @Test
  void refusesTheCopyOfADescendantThatWouldBeBornInAGuardedColumn() {
    guard(CardTypeMatch.any(), DOING);
    int written = purchases.log.facts().size();

    BoardError error = assertThrows(BoardError.class, () -> copy(MOVE));

    assertEquals(Code.CARD_GUARDED_COLUMN, error.code());
    assertEquals(List.of(ColumnGuard.START_RUN), error.allowedActions());
    assertEquals(List.of(), factsAfter(written));
  }

  @Test
  void copiesTheTreeWhenNoCopyIsBornInAGuardedColumn() {
    guard(CardTypeMatch.any(), DOING);

    assertEquals(TODO, copy(TAPE).card().column());
  }

  @Test
  void copiesIntoAColumnGuardedOnlyForAnotherCardType() {
    guard(CardTypeMatch.of(ORDER), DOING);

    assertEquals(TODO, copy(MOVE).card().column());
  }

  @Test
  void refusesToCopyAnArchivedCard() {
    archive(MOVE);

    assertFails(Code.CONFLICT,
        copyCard.execute(new CopyCard.Command(target(BOXES))));
  }

  @Test
  void refusesToChangeAnArchivedCardOrUseItAsReference() {
    archive(TAPE);
    MoveCard moveCard = new MoveCard(purchases.grants, purchases.boards,
        purchases.columns, purchases.cards,
        new RunStarts(purchases.bindings, PurchasesBoard::nextRun),
        purchases.tasks, CLOCK);
    AddChecklistItem addItem = new AddChecklistItem(purchases.grants,
        purchases.boards, purchases.cards, () -> new ChecklistItemId("i-1"),
        CLOCK);
    SetCardParent setParent = new SetCardParent(purchases.grants,
        purchases.boards, purchases.cards, CLOCK);

    assertFails(Code.CONFLICT, moveCard.execute(new MoveCard.Command(
        WORKSPACE, TAPE, DOING, Optional.empty(), Optional.empty(), REQUEST)));
    assertFails(Code.INVALID_INPUT, moveCard.execute(new MoveCard.Command(
        WORKSPACE, BOXES, TODO, Optional.of(TAPE), Optional.empty(),
        REQUEST)));
    assertFails(Code.CONFLICT, addItem
        .execute(new AddChecklistItem.Command(target(TAPE), "Comprar")));
    assertFails(Code.CONFLICT,
        setParent.execute(new SetCardParent.Command(target(HOUSE), TAPE)));
  }

  @Test
  void typeIdsStayOutOfTheCopyOfAnUntypedTree() {
    copy(TAPE);

    Card copied = stored(new CardId("copy-1"));
    assertEquals(Optional.<CardTypeId>empty(), copied.type());
    assertEquals("Fita (cópia)", copied.title());
  }
}
