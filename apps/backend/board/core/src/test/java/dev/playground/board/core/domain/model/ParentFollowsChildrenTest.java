package dev.playground.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ParentFollowsChildrenTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId BOARD = new BoardId("b-1");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final ColumnId DONE = new ColumnId("c-done");
  private static final Revision SAVED = new Revision(1);
  private static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");

  private static Board board(Set<BoardRule> rules, Optional<ColumnId> done) {
    return new Board(BOARD, WORKSPACE, "Mudança", CodePrefix.standard(),
        new BoardRules(rules), done, BoardLabels.none(), 5, 4, SAVED);
  }

  private static Board following() {
    return board(Set.of(BoardRule.PARENT_FOLLOWS_CHILDREN), Optional.of(DONE));
  }

  private static Card parent(ColumnId column, Map<ColumnId, Integer> counts) {
    return new Card(new CardId("card-p"), BOARD, column, 1, Position.first(),
        "Pai", "", Optional.empty(), CardFieldValues.none(), List.of(),
        Optional.empty(), Checklist.none(), Optional.empty(), Optional.empty(),
        List.of(), new ChildCounts(counts), 0, SAVED);
  }

  private static Card archived(Card card) {
    return new Card(card.id(), card.board(), card.column(), card.number(),
        card.position(), card.title(), card.description(), card.type(),
        card.fields(), card.labels(), card.due(), card.checklist(),
        card.assignee(), card.parent(), card.blockers(), card.relations(),
        card.children(),
        card.attachments(), Optional.of(new Archival(NOW, card.id())),
        card.revision());
  }

  @Test
  void sendsTheParentToTheDoneColumnWhenEveryChildIsThere() {
    Card parent = parent(DOING, Map.of(DONE, 2));

    assertEquals(Optional.of(DONE),
        new ParentFollowsChildren(following(), parent).destination());
  }

  @Test
  void keepsTheParentWhileAChildIsOutsideTheDoneColumn() {
    Card parent = parent(DOING, Map.of(DONE, 1, DOING, 1));

    assertEquals(Optional.empty(),
        new ParentFollowsChildren(following(), parent).destination());
  }

  @Test
  void keepsTheParentWithoutChildren() {
    Card parent = parent(DOING, Map.of());

    assertEquals(Optional.empty(),
        new ParentFollowsChildren(following(), parent).destination());
  }

  @Test
  void keepsTheParentThatIsAlreadyInTheDoneColumn() {
    Card parent = parent(DONE, Map.of(DONE, 1));

    assertEquals(Optional.empty(),
        new ParentFollowsChildren(following(), parent).destination());
  }

  @Test
  void keepsTheArchivedParent() {
    Card parent = archived(parent(DOING, Map.of(DONE, 1)));

    assertEquals(Optional.empty(),
        new ParentFollowsChildren(following(), parent).destination());
  }

  @Test
  void keepsTheParentWhenTheRuleIsOff() {
    Board board = board(Set.of(BoardRule.PARENT_WAITS_CHILDREN),
        Optional.of(DONE));

    assertEquals(Optional.empty(),
        new ParentFollowsChildren(board, parent(DOING, Map.of(DONE, 1)))
            .destination());
  }

  @Test
  void keepsTheParentWhenTheBoardHasNoDoneColumn() {
    Board board = board(Set.of(BoardRule.PARENT_FOLLOWS_CHILDREN),
        Optional.empty());

    assertEquals(Optional.empty(),
        new ParentFollowsChildren(board, parent(DOING, Map.of(DONE, 1)))
            .destination());
  }

  @Test
  void requiresTheBoardAndTheParent() {
    Card parent = parent(DOING, Map.of(DONE, 1));
    Board board = following();

    assertThrows(NullPointerException.class,
        () -> new ParentFollowsChildren(null, parent));
    assertThrows(NullPointerException.class,
        () -> new ParentFollowsChildren(board, null));
  }
}
