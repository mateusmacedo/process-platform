package dev.processplatform.access.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

class WorkspaceTest {

  private static Workspace workspace(String id, String name) {
    return new Workspace(new WorkspaceId(id), name);
  }

  @Test
  void normalizesTheNameWithoutSurroundingSpacesOrCase() {
    assertEquals("jurídico", workspace("w-1", " JURÍDICO ").normalizedName());
  }

  @Test
  void ordersByTheNormalizedNameIgnoringCase() {
    Workspace legal = workspace("w-1", "Legal");
    Workspace accounting = workspace("w-2", "accounting");
    Workspace operations = workspace("w-3", "OPERATIONS");

    List<Workspace> sorted = Stream.of(operations, legal, accounting)
        .sorted(Workspace.BY_NAME).toList();

    assertEquals(List.of(accounting, legal, operations), sorted);
  }

  @Test
  void breaksATieOfNamesByTheId() {
    Workspace lower = workspace("w-2", "legal");
    Workspace upper = workspace("w-1", "LEGAL");

    List<Workspace> sorted = Stream.of(lower, upper)
        .sorted(Workspace.BY_NAME).toList();

    assertEquals(List.of(upper, lower), sorted);
  }
}
