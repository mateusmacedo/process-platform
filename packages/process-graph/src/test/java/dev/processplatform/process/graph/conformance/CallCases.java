package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunDriver.startedAt;
import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.StartGraphs.alternatives;
import static dev.processplatform.process.graph.domain.model.StartGraphs.by;
import static dev.processplatform.process.graph.domain.model.StartGraphs.byMessage;
import static dev.processplatform.process.graph.domain.model.StartGraphs.plain;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;

/** A chamada a outro processo: o que vai e o que volta. */
final class CallCases {

  private CallCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("08:08-055",
            "O processo chamado começa com as entradas que a chamada mandou",
            CallCases::theCalledProcessReadsTheInputsOfTheCall),
        new ConformanceCase("08:08-055",
            "O controle volta à chamada, que mantém as entradas mandadas",
            CallCases::theControlReturnsToTheCall),
        new ConformanceCase("10:10-091",
            "O processo chamado começa pelo Início sem gatilho, e o Início com "
                + "evento só inicia o processo no nível superior",
            CallCases::theCallIgnoresTheStartsWithEvent));
  }

  private static RunDriver calling() {
    Node call = subprocess("pay", charging())
        .with(NodeField.CALLED, new CalledProcess("p-pay", "Pagamento", 3))
        .with(NodeField.DATA_INPUTS,
            List.of(new DataMapping("i1", "valor", "150.0")))
        .with(NodeField.DATA_OUTPUTS,
            List.of(new DataMapping("o1", "recibo", "etapas.cobrar.numero")));
    return RunDriver.startedWithChildRuns(around(call),
        new ScriptedExpressions().returning("150.0", 150.0));
  }

  /** O processo chamado: um bloco que cobra o valor recebido. */
  private static Graph charging() {
    return around(subprocess("charge", around(task("t")))
        .with(NodeField.DATA_INPUTS,
            List.of(new DataMapping("i1", "cobrado", "entrada.valor"))));
  }

  private static void theCalledProcessReadsTheInputsOfTheCall() {
    Map<String, Object> sent = calling().state().data().get("pay").inputs();

    RunDriver child = RunDriver.started(
        RunGraphs.plan(charging()).asCalled().withInputs(sent));

    assertEquals(Map.of("cobrado", 150.0),
        child.effect(RunEffect.SubprocessEntered.class).inputs());
    child.apply(complete("charge/t"));
    child.assertFinishedWith("Concluído");
  }

  private static void theControlReturnsToTheCall() {
    RunDriver caller = calling();
    assertEquals(List.of("pay"), caller.refs());

    caller.apply(new RunEvent.ChildFinished("pay", null,
        Map.of("cobrar", Map.of("numero", "R-1"))));

    assertEquals(Map.of("recibo", "R-1"), caller.values("pay"));
    assertEquals(Map.of("valor", 150.0),
        caller.state().data().get("pay").inputs());
    caller.assertFinishedWith("Concluído");
  }

  private static void theCallIgnoresTheStartsWithEvent() {
    Graph process = alternatives(plain("s"), byMessage("sm", "pedido"));

    RunDriver called = RunDriver.started(RunGraphs.plan(process).asCalled());
    RunDriver topLevel = startedAt(process, by("sm", Map.of("numero", 42.0)));

    assertEquals(List.of("t-s"), called.refs());
    assertEquals(List.of("t-sm"), topLevel.refs());
  }
}
