package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.BRUNO;
import static dev.processplatform.run.core.RunSamples.NOW;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;

class MigrationPlanTest {

  private static final MigrationPlanId PLAN = new MigrationPlanId("plan-1");
  private static final ProcessRef V2 = new ProcessRef("p-buy", 2);
  private static final ProcessRef V3 = new ProcessRef("p-buy", 3);

  @Test
  void startsWithTheStableIdsThatExistInBothVersions() {
    Graph from = Graph.of(List.of(Node.of("a", NodeKind.TASK, "A"),
        Node.of("b", NodeKind.TASK, "B")), List.of());
    Graph to = Graph.of(List.of(Node.of("a", NodeKind.TASK, "A"),
        Node.of("c", NodeKind.TASK, "C")), List.of());
    MigrationPlan plan = MigrationPlan.create(PLAN, WORKSPACE, V2, V3, from,
        to, Actor.of(BRUNO), NOW);
    assertEquals(Map.of("a", "a"), plan.nodeMap());
    assertEquals(Optional.empty(), plan.targetOf("b"));
    assertEquals(Revision.unsaved(), plan.revision());
  }

  @Test
  void refusesTheSameVersionAsOriginAndTarget() {
    Revision unsaved = Revision.unsaved();
    Actor author = Actor.of(BRUNO);
    assertThrows(MigrationError.class, () -> new MigrationPlan(PLAN, WORKSPACE,
        V2, V2, Map.of(), unsaved, author, NOW));
  }

  @Test
  void refusesVersionsOfDifferentProcesses() {
    ProcessRef otherProcess = new ProcessRef("outro", 3);
    Revision unsaved = Revision.unsaved();
    Actor author = Actor.of(BRUNO);
    assertThrows(MigrationError.class, () -> new MigrationPlan(PLAN, WORKSPACE,
        V2, otherProcess, Map.of(), unsaved, author, NOW));
  }

  @Test
  void editingRaisesTheRevisionAndRefusesAStaleRead() {
    MigrationPlan created = new MigrationPlan(PLAN, WORKSPACE, V2, V3,
        Map.of("a", "a"), Revision.unsaved(), Actor.of(BRUNO), NOW);
    MigrationPlan edited = created.withNodeMap(Map.of("a", "c"),
        created.revision(), Actor.of(BRUNO), NOW);
    assertEquals(new Revision(1), edited.revision());
    assertEquals(Optional.of("c"), edited.targetOf("a"));
    Revision stale = created.revision();
    Actor author = Actor.of(BRUNO);
    assertThrows(MigrationError.class,
        () -> edited.withNodeMap(Map.of(), stale, author, NOW));
  }
}
