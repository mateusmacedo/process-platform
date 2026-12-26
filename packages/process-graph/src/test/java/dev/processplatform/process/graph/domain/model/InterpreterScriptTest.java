package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.ErrorGraphs.catching;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.ScriptGraphs.SCRIPT;
import static dev.processplatform.process.graph.domain.model.ScriptGraphs.result;
import static dev.processplatform.process.graph.domain.model.ScriptGraphs.script;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.process.graph.domain.model.ActivityField.Type;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

class InterpreterScriptTest {

  private static final String DIVIDED = "A expressão divide por zero.";
  private static final StepField TOTAL = result("total", Type.NUMBER);

  private static RunDriver returning(Object value, StepField... results) {
    return RunDriver.started(guarded(script("s1", results)),
        new ScriptedExpressions().returning(SCRIPT, value));
  }

  private static RunDriver failing(Node... boundaries) {
    return RunDriver.started(guarded(script("s1", TOTAL), boundaries),
        new ScriptedExpressions().failing(SCRIPT, DIVIDED));
  }

  private static boolean has(RunDriver run,
      Class<? extends RunEffect> type) {
    return run.effects().stream().anyMatch(type::isInstance);
  }

  @Test
  void keepsTheResultsAndShowsThemInTheTrail() {
    RunDriver run = returning(
        Map.of("total", 12.0, "alcada", "diretoria", "revisar", true, "vence",
            "2026-12-31"),
        TOTAL, result("alcada", Type.TEXT), result("revisar", Type.BOOLEAN),
        result("vence", Type.DATE));

    assertEquals(List.of("after"), run.refs());
    assertEquals(Map.of("total", 12.0, "alcada", "diretoria", "revisar", true,
        "vence", "2026-12-31"), run.values("s1"));
    RunEffect.StepResolved resolved = run
        .effect(RunEffect.StepResolved.class);
    assertEquals(RunEffect.ResolvedBy.ENGINE, resolved.by());
    assertEquals(List.of("total", "alcada", "revisar", "vence"), resolved
        .entries().stream().map(RunEffect.Entry::label).toList());
    assertFalse(has(run, RunEffect.StepOpened.class)
        && run.effect(RunEffect.StepOpened.class).step().equals("s1"));
  }

  @Test
  void aFalseOrBlankResultIsAResult() {
    RunDriver run = returning(Map.of("revisar", false, "alcada", ""),
        result("revisar", Type.BOOLEAN), result("alcada", Type.TEXT));

    assertEquals(Map.of("revisar", false, "alcada", ""), run.values("s1"));
  }

  static Stream<Arguments> refusedResults() {
    return Stream.of(
        Arguments.of(10.0, RunScripts.NOT_A_MAP),
        Arguments.of(Map.of(),
            "O resultado do script não serve: faltou \"total\"."),
        Arguments.of(Map.of("total", "12"),
            "O resultado do script não serve: \"total\" não é número."),
        Arguments.of(Map.of("total", 1.0, "segredo", 2.0),
            "O resultado do script não serve: chaves que não estão nos"
                + " resultados declarados: 1."),
        Arguments.of(Map.of("outro", 1.0),
            "O resultado do script não serve: faltou \"total\"; chaves que"
                + " não estão nos resultados declarados: 1."));
  }

  @ParameterizedTest
  @MethodSource("refusedResults")
  void theResultThatDoesNotServeStopsTheStep(Object returned,
      String reason) {
    RunDriver run = returning(returned, TOTAL);

    assertEquals(reason,
        run.effect(RunEffect.ScriptStopped.class).reason());
    assertEquals(List.of("s1"), run.refs());
  }

  @Test
  void theFailureNobodyCatchesStopsTheStepWithTheReason() {
    RunDriver run = failing(catching("b", "s1", "estoque"));

    RunToken stopped = run.state().tokens().get(0);
    assertEquals(new RunEffect.ScriptStopped("s1", "s1", stopped.id(),
        "script_error", DIVIDED), run.effect(RunEffect.ScriptStopped.class));
    assertEquals(new RunEffect.NodeProblem("s1", "s1", "script-failed",
        DIVIDED), run.effect(RunEffect.NodeProblem.class));
    assertEquals(RunToken.State.PENDING, stopped.state());
    assertFalse(has(run, RunEffect.ErrorThrown.class));
  }

  @Test
  void theCaughtFailureFollowsTheBoundaryWithTheCodeAndTheReason() {
    RunDriver run = failing(
        ErrorGraphs.capturing(catching("b", "s1", null), "falha"));

    assertEquals(List.of("r-b"), run.refs());
    assertEquals(RunEffect.ErrorOrigin.ACTIVITY,
        run.effect(RunEffect.ErrorThrown.class).origin());
    assertEquals("b", run.effect(RunEffect.ErrorCaught.class).exception());
    assertTrue(has(run, RunEffect.NodeProblem.class));
    assertFalse(has(run, RunEffect.ScriptStopped.class));
  }

  @Test
  void theFailureInAChildRunGoesUpToTheCallerThatCatchesIt() {
    RunDriver run = RunDriver.started(
        RunGraphs.plan(guarded(script("s1", TOTAL)))
            .asCalled(new CaughtByCaller(true, List.of())),
        new ScriptedExpressions().failing(SCRIPT, DIVIDED));

    assertEquals("script_error",
        run.effect(RunEffect.ErrorPropagated.class).errorCode());
    assertEquals(RunState.Status.COMPLETED, run.state().status());
  }

  /** O dado muda entre as duas tentativas: a segunda lê o de agora. */
  @Test
  void tryingAgainRunsTheScriptWithTheCurrentData() {
    ScriptedExpressions expressions = new ScriptedExpressions()
        .failing(SCRIPT, DIVIDED);
    RunDriver run = RunDriver.started(guarded(script("s1", TOTAL)),
        expressions);
    String first = run.state().tokens().get(0).id();

    run.apply(new RunEvent.Reopen("s1", first));
    String second = run.state().tokens().get(0).id();
    expressions.returning(SCRIPT, Map.of("total", 5.0));
    run.apply(new RunEvent.Reopen("s1", second));

    assertNotEquals(first, second);
    assertEquals(List.of("after"), run.refs());
    assertEquals(Map.of("total", 5.0), run.values("s1"));
  }

  @Test
  void aPersonConcludesTheStoppedStepWithEveryResult() {
    RunDriver run = failing();

    assertEquals("missing-fields", run.refuse(complete("s1")).code());
    run.apply(complete("s1", Map.of("total", 7.0)));

    assertEquals(List.of("after"), run.refs());
    assertEquals(Map.of("total", 7.0), run.values("s1"));
  }

  @Test
  void aPersonMaySkipTheStoppedStep() {
    RunDriver run = failing();

    run.apply(new RunEvent.Skip("s1", null, List.of(), "sem o total"));

    assertEquals(List.of("after"), run.refs());
    assertEquals(Map.of(), run.values("s1"));
  }

  @Test
  void theFormatThatDoesNotRunHereStopsTheStep() {
    Node javascript = script("s1", TOTAL).with(NodeField.SCRIPT_FORMAT,
        "text/javascript");

    RunDriver run = RunDriver.started(guarded(javascript));

    assertEquals(RunScripts.UNKNOWN_FORMAT,
        run.effect(RunEffect.ScriptStopped.class).reason());
  }

  @Test
  void theScriptOfASubprocessReadsItsInputs() {
    Node inner = script("s1", TOTAL);
    Node block = RunGraphs.subprocess("sp", TestGraphs.around(inner)).with(
        NodeField.DATA_INPUTS,
        List.of(new DataMapping("i1", "limite", "\"limite\"")));

    RunDriver run = RunDriver.started(TestGraphs.around(block),
        new ScriptedExpressions().returning("\"limite\"", 30.0)
            .returning(SCRIPT, Map.of("total", 1.0))
            .computing(SCRIPT, scope -> new ExpressionEngine.Evaluated(
                Map.of("total", scope.input().get("limite")))));

    assertEquals(Map.of("total", 30.0), run.values("sp/s1"));
  }

  @Test
  void onlyTheFieldsWithATypeOfAnActivityOutputAreResults() {
    Node block = script("s1", TOTAL, RunGraphs.list("itens", "text"),
        result("revisar", Type.BOOLEAN));

    List<StepField> results = RunGraphs.plan(guarded(block)).stepAt("s1")
        .orElseThrow().fields();

    assertEquals(List.of("total", "revisar"),
        results.stream().map(StepField::id).toList());
    assertEquals(List.of(true, false),
        results.stream().map(StepField::required).toList());
    assertFalse(ScriptBlocks.isScript(node("t", NodeKind.TASK)));
  }
}
