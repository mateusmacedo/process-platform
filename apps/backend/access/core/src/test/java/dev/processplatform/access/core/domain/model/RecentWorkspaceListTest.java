package dev.processplatform.access.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

class RecentWorkspaceListTest {

  @Test
  void putsTheOpenedWorkspaceFirst() {
    RecentWorkspaceList list = RecentWorkspaceList.none().opened(id(1))
        .opened(id(2));

    assertEquals(List.of(id(2), id(1)), list.ids());
  }

  @Test
  void movesAReopenedWorkspaceToTheFrontWithoutRepeatingIt() {
    RecentWorkspaceList list = RecentWorkspaceList.none().opened(id(1))
        .opened(id(2)).opened(id(1));

    assertEquals(List.of(id(1), id(2)), list.ids());
  }

  @Test
  void keepsOnlyTheFiveNewest() {
    RecentWorkspaceList list = IntStream.rangeClosed(1, 6).boxed().reduce(
        RecentWorkspaceList.none(),
        (opened, number) -> opened.opened(id(number)),
        (left, right) -> right);

    assertEquals(List.of(id(6), id(5), id(4), id(3), id(2)), list.ids());
  }

  @Test
  void keepsTheOrderOfTheReachableOnes() {
    RecentWorkspaceList list = RecentWorkspaceList.none().opened(id(1))
        .opened(id(2)).opened(id(3));

    assertEquals(List.of(id(3), id(1)), list.among(Set.of(id(1), id(3))));
  }

  private static WorkspaceId id(int number) {
    return new WorkspaceId("w-" + number);
  }
}
