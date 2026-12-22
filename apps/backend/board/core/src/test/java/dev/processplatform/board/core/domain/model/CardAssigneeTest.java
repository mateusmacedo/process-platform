package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.CardFact.CardAssigned;
import dev.processplatform.board.core.domain.model.CardFact.CardUnassigned;

class CardAssigneeTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-1");
  private static final Authorship BY = new Authorship(LEGAL,
      Actor.of(new PersonId("p-ana")), Instant.parse("2026-12-06T12:00:00Z"));
  private static final PersonId BRUNO = new PersonId("p-bruno");
  private static final PersonId CARLA = new PersonId("p-carla");

  private static Card cardWith(Optional<PersonId> assignee) {
    return new Card(new CardId("card-1"), new BoardId("b-1"),
        new ColumnId("c-todo"), 1, Position.first(), "Comprar café", "",
        Optional.empty(), CardFieldValues.none(), List.of(), Optional.empty(),
        Checklist.none(), assignee, Optional.empty(), 0, new Revision(1));
  }

  @Test
  void assignsTheMemberWithTheNameOfTheMomentInTheFact() {
    Change<Card> change = CardAssignment.assignTo(cardWith(Optional.empty()),
        new WorkspaceMember(LEGAL, BRUNO, "Bruno Lima"), BY);

    assertEquals(Optional.of(BRUNO), change.state().assignee());
    assertEquals(List.of(new CardAssigned(BY.occurrence("card-1"), "p-bruno",
        "Bruno Lima")), change.facts());
  }

  @Test
  void replacesTheAssignee() {
    Change<Card> change = CardAssignment.assignTo(cardWith(Optional.of(BRUNO)),
        new WorkspaceMember(LEGAL, CARLA, "Carla"), BY);

    assertEquals(Optional.of(CARLA), change.state().assignee());
    assertEquals(
        List.of(new CardAssigned(BY.occurrence("card-1"), "p-carla", "Carla")),
        change.facts());
  }

  @Test
  void keepsTheSameAssigneeWithoutFact() {
    Card card = cardWith(Optional.of(BRUNO));

    Change<Card> change = CardAssignment.assignTo(card,
        new WorkspaceMember(LEGAL, BRUNO, "Bruno"), BY);

    assertTrue(change.isEmpty());
    assertSame(card, change.state());
  }

  @Test
  void refusesAMemberOfAnotherWorkspace() {
    WorkspaceMember elsewhere = new WorkspaceMember(new WorkspaceId("w-2"),
        BRUNO, "Bruno");
    Card unassigned = cardWith(Optional.empty());

    assertThrows(IllegalArgumentException.class,
        () -> CardAssignment.assignTo(unassigned, elsewhere, BY));
  }

  @Test
  void unassignsWithWhoWasTheAssigneeInTheFact() {
    Change<Card> change = CardAssignment.unassign(cardWith(Optional.of(BRUNO)),
        BY);

    assertEquals(Optional.empty(), change.state().assignee());
    assertEquals(
        List.of(new CardUnassigned(BY.occurrence("card-1"), "p-bruno")),
        change.facts());
  }

  @Test
  void unassignsNothingWithoutAssignee() {
    Change<Card> change = CardAssignment.unassign(cardWith(Optional.empty()),
        BY);

    assertTrue(change.isEmpty());
  }

  @Test
  void keepsAnEmptyNameWhenTheAccessHasNone() {
    assertEquals("", new WorkspaceMember(LEGAL, BRUNO, null).name());
    assertEquals("Bruno", new WorkspaceMember(LEGAL, BRUNO, " Bruno ").name());
  }

  @Test
  void requiresTheWorkspaceAndThePersonOfTheMember() {
    assertThrows(NullPointerException.class,
        () -> new WorkspaceMember(null, BRUNO, "Bruno"));
    assertThrows(NullPointerException.class,
        () -> new WorkspaceMember(LEGAL, null, "Bruno"));
  }
}
