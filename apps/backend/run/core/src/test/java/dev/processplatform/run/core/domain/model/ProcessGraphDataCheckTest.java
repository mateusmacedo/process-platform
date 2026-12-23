package dev.processplatform.run.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunMigrationData;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.process.graph.domain.model.RunStepData;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

class ProcessGraphDataCheckTest {

  private static final RunLevel WITHOUT_FORM = levelOf(
      MigrationTestGraphs.humanTask());
  private static final RunLevel FORM = levelOf(MigrationTestGraphs.form());
  private static final RunLevel CONDITIONAL_FORM = levelOf(
      MigrationTestGraphs.conditionalForm());

  /** Toda regra resulta em verdadeiro. */
  private static final class AlwaysTrue implements ExpressionEngine {

    @Override
    public Evaluation evaluate(String expression, Scope scope) {
      return new Evaluated(true);
    }

    @Override
    public Check check(String expression) {
      return new Checked(List.of());
    }
  }

  private static RunLevel levelOf(Graph graph) {
    return RunLevel.of(graph, PublishedGraphs.none(), Semantics.CURRENT);
  }

  private static Optional<MigrationBlock> refusalWith(
      Map<String, Object> values) {
    return refusal(FORM, new FakeExpressionEngine(), values);
  }

  private static Optional<MigrationBlock> refusal(RunLevel target,
      ExpressionEngine expressions, Map<String, Object> values) {
    RunStep origin = WITHOUT_FORM.step("t1").orElseThrow();
    return new ProcessGraphDataCheck(expressions).refusal(target,
        Map.of("t1", new RunMigrationData.Carried(origin,
            new RunStepData(values, null, null, Map.of()))));
  }

  @Test
  void aValueThatFitsTheTargetFieldIsAccepted() {
    assertTrue(refusalWith(Map.of("campo_q", 3)).isEmpty());
  }

  @Test
  void aValueThatDoesNotFitIsDataInvalid() {
    assertEquals(Optional.of(MigrationBlock.DATA_INVALID),
        refusalWith(Map.of("campo_q", "não é número")));
  }

  @Test
  void aRequiredFieldWithoutValueIsDataMissing() {
    assertEquals(Optional.of(MigrationBlock.DATA_MISSING),
        refusalWith(Map.of("outro", 1)));
  }

  @Test
  void aRequiredFieldHiddenInTheTargetIsNotMissing() {
    assertEquals(Optional.empty(), refusal(CONDITIONAL_FORM,
        new FakeExpressionEngine(), Map.of("quantidade", 3)));
  }

  @Test
  void aRequiredFieldShownInTheTargetIsDataMissing() {
    assertEquals(Optional.of(MigrationBlock.DATA_MISSING),
        refusal(CONDITIONAL_FORM, new AlwaysTrue(),
            Map.of("quantidade", 30)));
  }
}
