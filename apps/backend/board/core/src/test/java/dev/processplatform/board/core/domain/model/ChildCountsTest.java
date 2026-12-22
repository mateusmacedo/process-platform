package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class ChildCountsTest {

  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DONE = new ColumnId("c-done");

  @Test
  void countsTheChildrenThatEnterLeaveAndMoveBetweenColumns() {
    ChildCounts counts = ChildCounts.none().entered(TODO).entered(TODO)
        .moved(TODO, DONE);

    assertEquals(2, counts.total());
    assertEquals(1, counts.in(TODO));
    assertEquals(1, counts.in(DONE));
    assertEquals(Map.of(TODO, 1, DONE, 1), counts.byColumn());
    assertEquals(ChildCounts.none(), counts.left(TODO).left(DONE));
  }

  @Test
  void countsTheDoneChildrenOnlyWithADoneColumn() {
    ChildCounts counts = ChildCounts.none().entered(DONE);

    assertEquals(1, counts.doneIn(Optional.of(DONE)));
    assertEquals(0, counts.doneIn(Optional.of(TODO)));
    assertEquals(0, counts.doneIn(Optional.empty()));
  }

  @Test
  void dropsTheColumnsWithoutChildren() {
    assertEquals(ChildCounts.none(), new ChildCounts(Map.of(TODO, 0)));
  }

  @Test
  void refusesANegativeCountAndAChildThatIsNotThere() {
    Map<ColumnId, Integer> negative = Map.of(TODO, -1);
    ChildCounts none = ChildCounts.none();

    assertThrows(IllegalArgumentException.class,
        () -> new ChildCounts(negative));
    assertThrows(IllegalStateException.class, () -> none.left(TODO));
  }
}
