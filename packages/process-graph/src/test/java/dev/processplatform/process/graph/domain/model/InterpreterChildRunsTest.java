package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * O subprocesso que chama uma versão publicada como execução filha
 * (ADR 0043): a ficha espera a filha, as saídas saem do que a filha oferece,
 * e o incidente da filha reabre, pula ou conclui a etapa.
 */
class InterpreterChildRunsTest {

  private static final CalledProcess CALLED = new CalledProcess("p-pay",
      "Pagamento", 3);

  /** O subprocesso "sp" chama a versão e declara a entrada e a saída. */
  static Node called() {
    Graph copy = around(task("inner"));
    return RunGraphs.subprocess("sp", copy).with(NodeField.CALLED, CALLED)
        .with(NodeField.DATA_INPUTS,
            List.of(new DataMapping("i1", "pedido", "1.0")))
        .with(NodeField.DATA_OUTPUTS, List.of(
            new DataMapping("o1", "total", "etapas.pagar.valor"),
            new DataMapping("o2", "situacao", "etapas.pagar.saida")));
  }

  /** O Início, o subprocesso "sp", a tarefa "after" e o Fim. */
  private static Graph flow(Node subprocess) {
    return graph(
        List.of(node("s", NodeKind.START), subprocess, task("after"),
            end("e")),
        List.of(link("s", "sp"), link("sp", "after"), link("after", "e")));
  }

  private static ScriptedExpressions expressions() {
    return new ScriptedExpressions().returning("1.0", 1.0);
  }

  private static RunDriver waitingChild() {
    return RunDriver.startedWithChildRuns(flow(called()), expressions());
  }

  private static String token(RunDriver driver) {
    return driver.state().tokens().get(0).id();
  }

  @Test
  void theTokenWaitsForTheChildWithTheInputsKeptInTheStep() {
    RunDriver driver = waitingChild();

    RunEffect.StepOpened opened = driver.effect(RunEffect.StepOpened.class);
    assertEquals("sp", opened.step());
    assertEquals(RunStep.Waiting.CHILD, opened.waiting());
    assertEquals(List.of("sp"), driver.refs());
    assertEquals(Map.of("pedido", 1.0),
        driver.state().data().get("sp").inputs());
    RunStep step = driver.plan().step("sp").orElseThrow();
    assertTrue(step.runsAsChild());
    assertEquals(CALLED, step.child());
    assertNull(step.inner());
    assertEquals(RunStep.Resolution.COMPLETE, step.resolution());
    assertEquals(CancelPropagation.CANCEL, step.cancelPropagation());
  }

  @Test
  void withoutTheChildRunsTheCalledSubprocessRunsTheCopyInside() {
    RunDriver driver = RunDriver.started(flow(called()), expressions());

    assertEquals(List.of("sp", "sp/inner"), driver.refs());
    assertFalse(driver.plan().step("sp").orElseThrow().runsAsChild());
  }

  @Test
  void aSubprocessDrawnInsideStaysEmbeddedWithTheChildRuns() {
    Node drawn = RunGraphs.subprocess("sp", around(task("inner")));

    RunDriver driver = RunDriver.startedWithChildRuns(flow(drawn),
        expressions());

    assertEquals(List.of("sp", "sp/inner"), driver.refs());
  }

  @Test
  void theChildThatFinishesGivesTheOutputsAndTheStepMovesOn() {
    RunDriver driver = waitingChild();

    driver.apply(new RunEvent.ChildFinished("sp", token(driver),
        Map.of("pagar", Map.of("valor", 30.0, "saida", "Pago"))));

    assertEquals(Map.of("total", 30.0, "situacao", "Pago"),
        driver.values("sp"));
    assertEquals(Map.of("pedido", 1.0),
        driver.state().data().get("sp").inputs());
    assertEquals(Map.of("total", 30.0, "situacao", "Pago"),
        driver.effect(RunEffect.SubprocessFinished.class).outputs());
    assertEquals(List.of("after"), driver.refs());
  }

  /** O subprocesso chamado cuja saída repete a entrada que ele recebeu. */
  private static RunDriver returningTheInput(Semantics semantics) {
    Node returning = called().with(NodeField.DATA_OUTPUTS,
        List.of(new DataMapping("o1", "pedido", "entrada.pedido")));
    return RunDriver.started(RunLevel.withChildRuns(flow(returning),
        PublishedGraphs.none(), semantics), expressions());
  }

  @Test
  void anOutputReadsTheInputsThatTheStepReceived() {
    RunDriver driver = returningTheInput(Semantics.CURRENT);

    driver.apply(
        new RunEvent.ChildFinished("sp", token(driver), Map.of()));

    assertEquals(Map.of("pedido", 1.0), driver.values("sp"));
    assertEquals(List.of("after"), driver.refs());
  }

  @Test
  void aVersionPublishedBeforeKeepsTheOutputWithoutTheInputs() {
    RunDriver driver = returningTheInput(new Semantics(5));

    driver.apply(
        new RunEvent.ChildFinished("sp", token(driver), Map.of()));

    assertEquals(Map.of(), driver.values("sp"));
    assertEquals(List.of("after"), driver.refs());
  }

  @Test
  void anOutputThatCannotBeComputedBecomesANotice() {
    RunDriver driver = waitingChild();

    driver.apply(new RunEvent.ChildFinished("sp", token(driver),
        Map.of("pagar", Map.of("valor", 30.0))));

    assertEquals(Map.of("total", 30.0), driver.values("sp"));
    assertEquals(RunRules.OUTPUTS_NOT_EVALUATED,
        driver.effect(RunEffect.NodeProblem.class).code());
  }

  @Test
  void theEndOfAChildIsRefusedOutsideTheStepThatWaitsForIt() {
    RunDriver driver = waitingChild();
    driver.apply(new RunEvent.ChildFinished("sp", token(driver), null));

    assertEquals(RunRefusal.NOT_ACTIONABLE, driver
        .refuse(new RunEvent.ChildFinished("after", null, Map.of())));
    assertEquals(Map.of(), new RunEvent.ChildFinished("sp", null, null)
        .offered());
  }

  @Test
  void theRetryReopensTheStepAsANewWaitForAnotherChild() {
    RunDriver driver = waitingChild();
    String first = token(driver);

    driver.apply(new RunEvent.Reopen("sp", first));

    RunEffect.StepOpened opened = driver.effect(RunEffect.StepOpened.class);
    assertEquals(RunStep.Waiting.CHILD, opened.waiting());
    assertNotEquals(first, opened.token());
    assertEquals(List.of("sp"), driver.refs());
  }

  @Test
  void theSkipMovesOnWithoutTheOutputsAndKeepsTheInputs() {
    RunDriver driver = waitingChild();

    driver.apply(new RunEvent.Skip("sp", token(driver), List.of(), "x"));

    assertEquals(Map.of(), driver.values("sp"));
    assertEquals(Map.of("pedido", 1.0),
        driver.state().data().get("sp").inputs());
    assertEquals(List.of("after"), driver.refs());
  }

  @Test
  void theConfirmationCompletesTheStepWithTheValuesOfTheOutputs() {
    RunDriver driver = waitingChild();
    List<RunOpenStep> open = RunOpenSteps.of(driver.plan(), driver.state(),
        expressions());

    driver.apply(new RunEvent.Complete("sp", token(driver),
        Map.of("total", "30", "outro", "fica de fora"), null));

    assertEquals(List.of("total", "situacao"),
        open.get(0).fields().stream().map(StepField::id).toList());
    assertEquals(Map.of("total", "30"), driver.values("sp"));
    assertEquals(Map.of("pedido", 1.0),
        driver.state().data().get("sp").inputs());
    assertEquals(List.of("after"), driver.refs());
  }

  @Test
  void anExceptionOnTheStepThatWaitsForTheChildIsRefusedUpToTheFourth() {
    RunLevel plan = RunLevel.withChildRuns(withException(),
        PublishedGraphs.none(), new Semantics(4));

    assertEquals(RunRefusal.NOT_ACTIONABLE, RunDriver
        .started(plan, expressions()).refuse(RunDriver.raise("sp", "x")));
  }

  @Test
  void anExceptionInterruptsTheStepThatWaitsForTheChild() {
    RunDriver driver = RunDriver.startedWithChildRuns(withException(),
        expressions());

    driver.apply(RunDriver.raise("sp", "x"));

    assertEquals("x",
        driver.effect(RunEffect.ExceptionRaised.class).exception());
    assertEquals(List.of("after"), driver.refs());
  }

  /** O subprocesso com uma borda sem definição, que leva à "after". */
  private static Graph withException() {
    return graph(
        List.of(node("s", NodeKind.START), called(),
            RunGraphs.exception("x", "sp"), task("after"), end("e")),
        List.of(link("s", "sp"), link("sp", "after"), link("x", "after"),
            link("after", "e")));
  }

  @Test
  void theOfferedDataOfARunHasTheValuesTheExitAndTheNote() {
    RunDriver driver = RunDriver.started(around(node("pagar",
        NodeKind.APPROVAL)), expressions());

    driver.apply(new RunEvent.Choose("pagar", null, List.of(Ports.APPROVED),
        Map.of(), "ok"));

    assertEquals(Map.of("pagar", Map.of("saida", "Aprovado", "parecer", "ok")),
        RunOutputs.offeredBy(driver.plan(), driver.state()));
  }

  @Test
  void readsTheCancelPropagationWrittenOnTheSubprocess() {
    NodeData letFinish = called()
        .with(NodeField.CANCEL_PROPAGATION, "let-finish").data();
    NodeData unknown = called()
        .with(NodeField.CANCEL_PROPAGATION, "other").data();

    assertEquals(CancelPropagation.LET_FINISH,
        CancelPropagation.of(letFinish));
    assertEquals(CancelPropagation.CANCEL, CancelPropagation.of(unknown));
    assertEquals("let-finish", CancelPropagation.LET_FINISH.value());
    assertEquals(List.of(), RunGraphs.plan(around(task("t"))).step("t")
        .orElseThrow().formFields());
  }
}
