package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** O que a execução filha lê do que a chamada mandou (BPMN 10.2.6). */
class InterpreterCallInputsTest {

  /** A tarefa {@code t} e o bloco {@code sp}, com a entrada dada. */
  private static RunLevel called(String expression) {
    return calledWith(subprocess("sp", around(task("inner"))), expression);
  }

  private static RunLevel calledWith(Node block, String expression) {
    Node reading = block.with(NodeField.DATA_INPUTS,
        List.of(new DataMapping("i1", "valor", expression)));
    return RunGraphs.plan(graph(
        List.of(node("s", NodeKind.START), task("t"), reading, end("e")),
        List.of(link("s", "t"), link("t", "sp"), link("sp", "e"))))
        .asCalled();
  }

  private static RunDriver reaching(RunLevel plan) {
    return RunDriver.started(plan).apply(complete("t"));
  }

  @Test
  void theChildReadsWhatTheCallSent() {
    RunDriver run = reaching(
        called("entrada.pedido").withInputs(Map.of("pedido", 7.0)));

    assertEquals(Map.of("valor", 7.0),
        run.effect(RunEffect.SubprocessEntered.class).inputs());
  }

  @Test
  void theInputTheCallDidNotSendBecomesANotice() {
    RunDriver run = reaching(
        called("entrada.pedido").withInputs(Map.of("cliente", "Ana")));

    assertEquals(RunRules.INPUTS_NOT_EVALUATED,
        run.effect(RunEffect.NodeProblem.class).code());
    assertEquals(List.of("sp", "sp/inner"), run.refs());
  }

  @Test
  void aRunThatNobodyCalledHasNoInputs() {
    RunDriver run = reaching(called("entrada.pedido"));

    assertEquals(Map.of(), run.plan().inputs());
    assertEquals(RunRules.INPUTS_NOT_EVALUATED,
        run.effect(RunEffect.NodeProblem.class).code());
  }

  @Test
  void theCanvasInsideReadsOnlyWhatItsOwnBlockDeclares() {
    Node inner = subprocess("deep", around(task("inner")))
        .with(NodeField.DATA_INPUTS,
            List.of(new DataMapping("i1", "copia", "entrada.pedido")));
    RunLevel plan = calledWith(subprocess("sp", around(inner)),
        "entrada.pedido").withInputs(Map.of("pedido", 7.0));

    RunDriver run = reaching(plan);

    assertEquals(Map.of("valor", 7.0),
        run.state().data().get("sp").inputs());
    assertEquals(Map.of(), run.state().data().get("sp/deep").inputs());
  }

  @Test
  void theResumedChildReadsTheInputsOfThePlan() {
    RunLevel plan = called("entrada.pedido")
        .withInputs(Map.of("pedido", 7.0));
    RunDriver run = RunDriver.resumed(plan, new ResumeEntry("t", "token-1", 2,
        List.of(), Map.of(), Map.of(), null, null, null));

    run.apply(complete("t"));

    assertEquals(Map.of("valor", 7.0),
        run.effect(RunEffect.SubprocessEntered.class).inputs());
  }

  @Test
  void theInputsStayWhenThePlanBecomesTheOneOfAChild() {
    RunLevel plan = called("entrada.pedido")
        .withInputs(Map.of("pedido", 7.0));

    assertEquals(Map.of("pedido", 7.0),
        plan.asCalled(CaughtByCaller.NONE).inputs());
  }

  @Test
  void theInputsDoNotChangeAfterTheStart() {
    Map<String, Object> sent = new HashMap<>(Map.of("pedido", 7.0));
    RunLevel plan = called("entrada.pedido").withInputs(sent);

    sent.put("pedido", 8.0);

    assertEquals(Map.of("pedido", 7.0), plan.inputs());
  }

  @Test
  void refusesAPlanWithoutTheMapOfInputs() {
    RunLevel plan = called("entrada.pedido");

    assertThrows(NullPointerException.class, () -> plan.withInputs(null));
  }
}
