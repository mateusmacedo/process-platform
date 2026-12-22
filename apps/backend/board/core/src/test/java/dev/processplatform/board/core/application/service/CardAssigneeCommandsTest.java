package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardFact.CardAssigned;
import dev.processplatform.board.core.domain.model.CardFact.CardUnassigned;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.Position;

class CardAssigneeCommandsTest {

  private static final CardId COFFEE = new CardId("card-7");
  private static final PersonId BRUNO = new PersonId("p-bruno");
  private static final PersonId CARLA = new PersonId("p-carla");
  private static final CardTarget TARGET = new CardTarget(WORKSPACE, COFFEE,
      Optional.empty(), REQUEST);

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final FixedPeople people = new FixedPeople();
  private final AssignCard assignCard = new AssignCard(purchases.grants,
      people, purchases.boards, purchases.cards, CLOCK);
  private final UnassignCard unassignCard = new UnassignCard(purchases.grants,
      purchases.boards, purchases.cards, CLOCK);

  @BeforeEach
  void storeTheCard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    purchases.cards.put(WORKSPACE, PurchasesBoard.card(COFFEE, TODO, 7,
        Position.first(), "Comprar café"));
    people.join(WORKSPACE, BRUNO, "Bruno Lima");
  }

  private CardView assign(PersonId person) {
    return await(
        assignCard.execute(new AssignCard.Command(TARGET, person)));
  }

  @Test
  void assignsAMemberOfTheWorkspace() {
    CardView view = assign(BRUNO);

    assertEquals(Optional.of(BRUNO), view.card().assignee());
    assertEquals(SAVED.next(), view.card().revision());
    assertEquals(List.of(new CardAssigned(occurrence("card-7"), "p-bruno",
        "Bruno Lima")), purchases.log.facts());
  }

  @Test
  void refusesWhoDoesNotParticipateInTheWorkspace() {
    assertFails(Code.INVALID_INPUT,
        assignCard.execute(new AssignCard.Command(TARGET, CARLA)));

    assertEquals(Optional.empty(),
        purchases.cards.get(WORKSPACE, COFFEE).assignee());
    assertEquals(0, purchases.cards.saves());
  }

  @Test
  void refusesWhoLeftTheWorkspaceAndKeepsTheAssigneeThatWas() {
    assign(BRUNO);
    people.leave(WORKSPACE, BRUNO);

    assertFails(Code.INVALID_INPUT,
        assignCard.execute(new AssignCard.Command(TARGET, BRUNO)));

    assertEquals(Optional.of(BRUNO),
        purchases.cards.get(WORKSPACE, COFFEE).assignee());
    assertEquals(1, purchases.cards.saves());
  }

  @Test
  void unassignsWhoLeftTheWorkspaceWithoutAskingTheAccess() {
    assign(BRUNO);
    people.leave(WORKSPACE, BRUNO);

    CardView view = await(unassignCard.execute(TARGET));

    assertEquals(Optional.empty(), view.card().assignee());
    assertEquals(new CardUnassigned(occurrence("card-7"), "p-bruno"),
        purchases.log.facts().get(1));
    assertEquals(1, people.queries());
  }

  @Test
  void writesNothingWhenTheAssigneeIsAlreadyAsAsked() {
    CardView unassigned = await(unassignCard.execute(TARGET));
    assign(BRUNO);

    CardView again = assign(BRUNO);

    assertEquals(SAVED, unassigned.card().revision());
    assertEquals(SAVED.next(), again.card().revision());
    assertEquals(1, purchases.cards.saves());
  }

  @Test
  void refusesWithoutPermissionBeforeAskingTheAccess() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    assertFails(Code.FORBIDDEN,
        assignCard.execute(new AssignCard.Command(TARGET, BRUNO)));

    assertEquals(0, people.queries());
  }

  @Test
  void asksTheAccessOnceAcrossTheAttempts() {
    purchases.cards.interfereWithSaves(() -> {
      purchases.touchCard(COFFEE);
      purchases.cards.interfereWithSaves(() -> {
      });
    });

    CardView view = assign(BRUNO);

    assertEquals(Optional.of(BRUNO), view.card().assignee());
    assertEquals(2, purchases.cards.saves());
    assertEquals(1, people.queries());
  }

  @Test
  void failsWithoutWritingWhenTheAccessDoesNotAnswer() {
    IllegalStateException down = new IllegalStateException("access fora");
    people.failWith(down);

    IllegalStateException failure = assertThrows(IllegalStateException.class,
        () -> assign(BRUNO));

    assertSame(down, failure);
    assertEquals(0, purchases.cards.saves());
  }
}
