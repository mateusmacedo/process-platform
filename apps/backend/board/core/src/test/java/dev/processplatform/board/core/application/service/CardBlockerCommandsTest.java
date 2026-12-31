package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.linked;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardFact.BlockerAdded;
import dev.processplatform.board.core.domain.model.CardFact.BlockerRemoved;
import dev.processplatform.board.core.domain.model.CardFact.CardRef;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.ChildCounts;

class CardBlockerCommandsTest {

  private static final CardId MOVE = new CardId("card-1");
  private static final CardId BOXES = new CardId("card-2");
  private static final CardId TRUCK = new CardId("card-3");
  private static final CardId KEYS = new CardId("card-4");
  private static final CardId GONE = new CardId("card-x");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final AddCardBlocker addCardBlocker = new AddCardBlocker(
      purchases.grants, purchases.boards, purchases.cards, CLOCK);
  private final RemoveCardBlocker removeCardBlocker = new RemoveCardBlocker(
      purchases.grants, purchases.boards, purchases.cards, CLOCK);

  @BeforeEach
  void storeTheCards() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    store(MOVE, "Mudança");
    store(BOXES, "Caixas");
    store(TRUCK, "Caminhão");
  }

  private void store(CardId id, String title, CardId... blockers) {
    purchases.cards.put(WORKSPACE, linked(id, TODO, 1, title,
        Optional.empty(), List.of(blockers), ChildCounts.none()));
  }

  private static CardTarget target(CardId card) {
    return new CardTarget(WORKSPACE, card, Optional.empty(), REQUEST);
  }

  private CardView block(CardId card, CardId blocker) {
    return await(addCardBlocker
        .execute(new AddCardBlocker.Command(target(card), blocker)));
  }

  private CardView unblock(CardId card, CardId blocker) {
    return await(removeCardBlocker
        .execute(new RemoveCardBlocker.Command(target(card), blocker)));
  }

  @Test
  void addsTheBlockerWithItsTitleInTheFact() {
    CardView view = block(MOVE, BOXES);

    assertEquals(List.of(BOXES), view.card().blockers());
    assertEquals(SAVED.next(), view.card().revision());
    assertEquals(List.of(new BlockerAdded(occurrence("card-1"),
        new CardRef("card-2", "Caixas"))), purchases.log.facts());
  }

  @Test
  void keepsABlockerThatIsAlreadyThereWithoutWriting() {
    block(MOVE, BOXES);

    CardView view = block(MOVE, BOXES);

    assertEquals(SAVED.next(), view.card().revision());
    assertEquals(1, purchases.log.facts().size());
  }

  @Test
  void refusesABlockerThatAlreadyDependsOnTheCard() {
    store(BOXES, "Caixas", TRUCK);
    store(TRUCK, "Caminhão", MOVE);

    assertFails(Code.CONFLICT,
        addCardBlocker
            .execute(new AddCardBlocker.Command(target(MOVE), TRUCK)));
    assertFails(Code.CONFLICT,
        addCardBlocker
            .execute(new AddCardBlocker.Command(target(MOVE), BOXES)));
  }

  @Test
  void followsTheChainPastBlockersThatAreGoneOrSeenTwice() {
    store(BOXES, "Caixas", TRUCK, GONE);
    store(TRUCK, "Caminhão", KEYS);
    store(KEYS, "Chaves", TRUCK);

    CardView view = block(MOVE, BOXES);

    assertEquals(List.of(BOXES), view.card().blockers());
  }

  @Test
  void refusesABlockerThatIsMissingOrTheCardItself() {
    assertFails(Code.INVALID_INPUT,
        addCardBlocker.execute(new AddCardBlocker.Command(target(MOVE), GONE)));
    assertFails(Code.INVALID_INPUT,
        addCardBlocker.execute(new AddCardBlocker.Command(target(MOVE), MOVE)));
  }

  @Test
  void removesTheBlockerWithItsTitleInTheFact() {
    block(MOVE, BOXES);

    CardView view = unblock(MOVE, BOXES);

    assertEquals(List.of(), view.card().blockers());
    assertEquals(new BlockerRemoved(occurrence("card-1"),
        new CardRef("card-2", "Caixas")), purchases.log.facts().get(1));
  }

  @Test
  void removesABlockerWhoseCardIsGone() {
    store(MOVE, "Mudança", GONE);

    CardView view = unblock(MOVE, GONE);

    assertEquals(List.of(), view.card().blockers());
    assertEquals(List.of(new BlockerRemoved(occurrence("card-1"),
        new CardRef("card-x", null))), purchases.log.facts());
  }

  @Test
  void leavesTheCardAsItIsWhenTheBlockerIsNotThere() {
    CardView view = unblock(MOVE, BOXES);

    assertEquals(SAVED, view.card().revision());
    assertEquals(List.of(), purchases.log.facts());
  }

  @Test
  void refusesTheSecondOfTwoCrossedBlockersSavedAtTheSameTime() {
    purchases.cards.interfereWithSaves(() -> {
      purchases.cards.interfereWithSaves(() -> {
      });
      block(BOXES, MOVE);
    });

    assertFails(Code.CONFLICT, addCardBlocker
        .execute(new AddCardBlocker.Command(target(MOVE), BOXES)));

    assertEquals(List.of(),
        purchases.cards.get(WORKSPACE, MOVE).blockers());
  }
}
