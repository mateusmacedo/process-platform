package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardFact.CardChecklistChanged;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.ChecklistItem;
import dev.processplatform.board.core.domain.model.ChecklistItemId;
import dev.processplatform.board.core.domain.model.Position;

class ChecklistCommandsTest {

  private static final CardId COFFEE = new CardId("card-7");
  private static final CardTarget TARGET = new CardTarget(WORKSPACE, COFFEE,
      Optional.empty(), REQUEST);
  private static final ChecklistItemId FIRST = new ChecklistItemId("i-1");

  private final AtomicInteger ids = new AtomicInteger();
  private final PurchasesBoard purchases = new PurchasesBoard();
  private final AddChecklistItem addChecklistItem = new AddChecklistItem(
      purchases.grants, purchases.boards, purchases.cards,
      () -> new ChecklistItemId("i-" + ids.incrementAndGet()), CLOCK);
  private final CheckChecklistItem checkChecklistItem = new CheckChecklistItem(
      purchases.grants, purchases.boards, purchases.cards, CLOCK);
  private final UncheckChecklistItem uncheckChecklistItem = new UncheckChecklistItem(
      purchases.grants, purchases.boards, purchases.cards, CLOCK);
  private final RemoveChecklistItem removeChecklistItem = new RemoveChecklistItem(
      purchases.grants, purchases.boards, purchases.cards, CLOCK);

  @BeforeEach
  void storeTheCard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    purchases.cards.put(WORKSPACE, PurchasesBoard.card(COFFEE, TODO, 7,
        Position.first(), "Comprar café"));
  }

  private CardView add(String text) {
    return await(addChecklistItem
        .execute(new AddChecklistItem.Command(TARGET, text)));
  }

  @Test
  void addsTheItemsInOrderWithTheProgress() {
    add("Cotar");
    CardView view = add("Pagar");

    assertEquals(List.of(new ChecklistItem(FIRST, "Cotar", false),
        new ChecklistItem(new ChecklistItemId("i-2"), "Pagar", false)),
        view.card().checklist().items());
    assertEquals(List.of(new CardChecklistChanged(occurrence("card-7"), 0, 1),
        new CardChecklistChanged(occurrence("card-7"), 0, 2)),
        purchases.log.facts());
  }

  @Test
  void keepsTheSameItemIdWhenTheWriteIsTriedAgain() {
    purchases.cards.interfereWithSaves(() -> {
      purchases.touchCard(COFFEE);
      purchases.cards.interfereWithSaves(() -> {
      });
    });

    CardView view = add("Cotar");

    assertEquals(List.of(new ChecklistItem(FIRST, "Cotar", false)),
        view.card().checklist().items());
    assertEquals(2, purchases.cards.saves());
  }

  @Test
  void checksUnchecksAndRemovesTheItem() {
    add("Cotar");

    CardView checked = await(checkChecklistItem
        .execute(new CheckChecklistItem.Command(TARGET, FIRST)));
    CardView unchecked = await(uncheckChecklistItem
        .execute(new UncheckChecklistItem.Command(TARGET, FIRST)));
    CardView removed = await(removeChecklistItem
        .execute(new RemoveChecklistItem.Command(TARGET, FIRST)));

    assertEquals(1, checked.card().checklist().done());
    assertEquals(0, unchecked.card().checklist().done());
    assertEquals(0, removed.card().checklist().total());
    assertEquals(List.of(new CardChecklistChanged(occurrence("card-7"), 1, 1),
        new CardChecklistChanged(occurrence("card-7"), 0, 1),
        new CardChecklistChanged(occurrence("card-7"), 0, 0)),
        purchases.log.facts().subList(1, 4));
  }

  @Test
  void answersNotFoundForAnItemOutsideTheChecklist() {
    assertFails(Code.NOT_FOUND, checkChecklistItem
        .execute(new CheckChecklistItem.Command(TARGET, FIRST)));
    assertFails(Code.NOT_FOUND, removeChecklistItem
        .execute(new RemoveChecklistItem.Command(TARGET, FIRST)));
  }

  @Test
  void refusesABlankItem() {
    assertFails(Code.INVALID_INPUT, addChecklistItem
        .execute(new AddChecklistItem.Command(TARGET, " ")));
  }
}
