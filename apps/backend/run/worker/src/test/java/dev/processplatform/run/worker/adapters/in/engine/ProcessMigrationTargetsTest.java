package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedHashMap;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.worker.adapters.out.migration.ProcessMigrationTargets;

class ProcessMigrationTargetsTest {

  @Test
  void theMilestonesOfTheTargetDesignAreTheOnesItsNodesName() {
    Graph graph = around(task("t").with(NodeField.MILESTONE, "ativo"));
    RunLevel level = RunLevel.of(graph,
        PublishedGraphs.of(new LinkedHashMap<>()), Semantics.CURRENT,
        ActivityCatalog.BUILT_IN);

    assertEquals(List.of("ativo"), ProcessMigrationTargets.milestonesOf(level));
  }

  @Test
  void theMilestonesOfAnEmbeddedSubprocessAreIncluded() {
    Graph graph = around(subprocess("s",
        around(task("t").with(NodeField.MILESTONE, "aprovado"))));
    RunLevel level = RunLevel.of(graph,
        PublishedGraphs.of(new LinkedHashMap<>()), Semantics.CURRENT,
        ActivityCatalog.BUILT_IN);

    assertEquals(List.of("aprovado"),
        ProcessMigrationTargets.milestonesOf(level));
  }
}
