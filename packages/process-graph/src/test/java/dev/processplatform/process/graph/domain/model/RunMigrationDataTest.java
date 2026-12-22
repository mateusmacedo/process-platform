package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunGraphs.field;
import static dev.processplatform.process.graph.domain.model.RunGraphs.plan;
import static dev.processplatform.process.graph.domain.model.RunGraphs.required;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class RunMigrationDataTest {

  private static RunLevel target() {
    Node form = withFields(task("t1"), required("q", "number"),
        field("obs", "text"));
    return plan(graph(List.of(node("s", NodeKind.START), form, end("e")),
        List.of(link("s", "t1"), link("t1", "e"))));
  }

  private static RunStepData data(Map<String, Object> values) {
    return new RunStepData(values, null, null, Map.of());
  }

  @Test
  void aCarriedValueThatFitsTheTargetFieldHasNoProblem() {
    assertTrue(RunMigrationData.check(target(), Map.of("t1",
        data(Map.of("q", 1500, "obs", "ok")))).isEmpty());
  }

  @Test
  void aCarriedValueThatDoesNotFitIsInvalidWithItsField() {
    List<RunMigrationData.Problem> problems = RunMigrationData.check(target(),
        Map.of("t1", data(Map.of("q", "não é número"))));
    assertEquals(List.of(new RunMigrationData.Problem("t1",
        RunMigrationData.INVALID, List.of("Campo q"))), problems);
  }

  @Test
  void aRequiredFieldWithoutAValueIsMissing() {
    List<RunMigrationData.Problem> problems = RunMigrationData.check(target(),
        Map.of("t1", data(Map.of("obs", "só isto"))));
    assertEquals(List.of(new RunMigrationData.Problem("t1",
        RunMigrationData.MISSING, List.of("Campo q"))), problems);
  }

  @Test
  void dataOfAStepThatTheTargetDoesNotHaveIsNotChecked() {
    assertTrue(RunMigrationData.check(target(),
        Map.of("ghost", data(Map.of("q", "lixo")))).isEmpty());
  }

  @Test
  void aStepWithoutFieldsAcceptsAnyCarriedData() {
    RunLevel level = plan(graph(List.of(node("s", NodeKind.START),
        task("t1"), end("e")), List.of(link("s", "t1"), link("t1", "e"))));
    assertTrue(RunMigrationData.check(level, Map.of("t1",
        data(Map.of("qualquer", "coisa")))).isEmpty());
  }
}
