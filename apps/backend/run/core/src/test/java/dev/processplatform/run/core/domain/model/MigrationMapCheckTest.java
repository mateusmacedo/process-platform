package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.BRUNO;
import static dev.processplatform.run.core.RunSamples.NOW;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Interpreter;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.Semantics;

class MigrationMapCheckTest {

  private static final Interpreter INTERPRETER = new Interpreter(
      new FakeExpressionEngine());
  private static final ProcessRef V2 = new ProcessRef("p-buy", 2);
  private static final ProcessRef V3 = new ProcessRef("p-buy", 3);

  private static RunLevel level(Graph graph) {
    return RunLevel.of(graph, PublishedGraphs.none(), Semantics.CURRENT);
  }

  private static MigrationPlan plan(Map<String, String> mapping) {
    return new MigrationPlan(new MigrationPlanId("plan-1"), WORKSPACE, V2, V3,
        mapping, Revision.unsaved(), Actor.of(BRUNO), NOW);
  }

  private static List<MigrationError.Code> codesOf(
      List<MigrationMapCheck.Problem> problems) {
    return problems.stream().map(MigrationMapCheck.Problem::code).toList();
  }

  @Test
  void aPersonTaskMappedToAPersonTaskIsValid() {
    RunLevel human = level(MigrationTestGraphs.humanTask());
    assertTrue(MigrationMapCheck.check(plan(Map.of("t1", "t1")), human, human,
        INTERPRETER).isEmpty());
  }

  @Test
  void aMissingTargetIsAPlanError() {
    RunLevel human = level(MigrationTestGraphs.humanTask());
    assertEquals(List.of(MigrationError.Code.PLAN_INVALID),
        codesOf(MigrationMapCheck.check(plan(Map.of("t1", "nada")), human,
            human, INTERPRETER)));
  }

  @Test
  void aTargetThatCannotBeResumedIsReported() {
    RunLevel human = level(MigrationTestGraphs.humanTask());
    assertEquals(List.of(MigrationError.Code.TARGET_NOT_RESUMABLE),
        codesOf(MigrationMapCheck.check(plan(Map.of("t1", "e")), human, human,
            INTERPRETER)));
  }

  @Test
  void aWaitingSourceMappedToAnotherWaitingTypeIsAPlanError() {
    RunLevel human = level(MigrationTestGraphs.humanTask());
    RunLevel timer = level(MigrationTestGraphs.timer());
    assertEquals(List.of(MigrationError.Code.PLAN_INVALID),
        codesOf(MigrationMapCheck.check(plan(Map.of("t1", "t1")), human, timer,
            INTERPRETER)));
  }

  @Test
  void aNonWaitingSourceIsNotCheckedAgainstTheTarget() {
    RunLevel merge = level(MigrationTestGraphs.merge());
    RunLevel human = level(MigrationTestGraphs.humanTask());
    assertTrue(MigrationMapCheck.check(plan(Map.of("t1", "t1")), merge, human,
        INTERPRETER).isEmpty());
  }

  @Test
  void twoSourcesIntoTheSameTargetAreAPlanError() {
    RunLevel human = level(MigrationTestGraphs.humanTask());

    List<MigrationMapCheck.Problem> problems = MigrationMapCheck.check(
        plan(Map.of("t1", "t1", "t2", "t1")), human, human, INTERPRETER);

    assertTrue(problems.stream()
        .anyMatch(problem -> problem.message().contains("mesmo destino")));
  }
}
