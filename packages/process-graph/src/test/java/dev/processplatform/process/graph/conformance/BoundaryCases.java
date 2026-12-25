package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.domain.model.EscalationGraphs.nonInterrupting;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.field;
import static dev.processplatform.process.graph.domain.model.RunGraphs.split;
import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.BoundaryGraphs;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunRefusal;
import dev.processplatform.process.graph.domain.model.RunSignal;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.process.graph.domain.model.SignalGraphs;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/** O evento de borda, com o que interromper tira e o que o modo mantém. */
final class BoundaryCases {

  private BoundaryCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("01:01-603",
            "A borda que não interrompe deixa a atividade concluir",
            BoundaryCases::letsTheActivityComplete),
        new ConformanceCase("01:01-642",
            "O evento durante a atividade leva o fluxo ao caminho da borda",
            BoundaryCases::takesTheExceptionPath),
        new ConformanceCase("10:10-145",
            "Interromper o subprocesso consome as fichas de dentro dele",
            BoundaryCases::consumesTheTokensOfTheSubprocess),
        new ConformanceCase("10:10-255",
            "O sinal interrompe toda atividade que o escuta, sem ser um erro",
            BoundaryCases::reachesEveryActivityThatListens),
        new ConformanceCase("10:10-267",
            "Sem cancelar a atividade, vários tratadores rodam ao mesmo tempo",
            BoundaryCases::runsTheHandlerManyTimes),
        new ConformanceCase("10:10-322",
            "Interromper cancela todas as instâncias da atividade",
            BoundaryCases::cancelsEveryInstance),
        new ConformanceCase("10:10-323",
            "Mensagem, sinal e tempo disparam com a atividade ativa",
            BoundaryCases::keepsTheActivityOnEachTrigger),
        new ConformanceCase("11:11-100",
            "O disparo é consumido uma vez e a atividade é cancelada",
            BoundaryCases::consumesTheOccurrence),
        new ConformanceCase("11:11-103",
            "A atividade termina e uma ficha segue pela borda",
            BoundaryCases::terminatesTheActivity),
        new ConformanceCase("11:11-106",
            "A atividade continua e outra ficha segue pela borda em paralelo",
            BoundaryCases::generatesAParallelToken),
        new ConformanceCase("11:11-109",
            "O caminho da borda não vê os dados de dentro do subprocesso",
            BoundaryCases::handlesOutsideOfTheSubprocess));
  }

  private static RunSignal closed() {
    return new RunSignal(SignalGraphs.CLOSED, Map.of());
  }

  private static Node closing(String id, String activity) {
    return SignalGraphs.catching(id, activity, "fechado");
  }

  private static Node cancelling(String activity) {
    return MessageGraphs.catching("b", activity, "cancelado");
  }

  private static RunEvent cancelled(String activity) {
    return new RunEvent.MessageReceived(activity, null,
        MessageGraphs.CANCELLED, Map.of());
  }

  private static void letsTheActivityComplete() {
    RunDriver run = RunDriver.started(
        SignalGraphs.guarded(task("t"), nonInterrupting(closing("b", "t"))));

    run.receive(closed()).apply(complete("t"));

    assertEquals(Set.of("after", "r-b"), Set.copyOf(run.refs()));
  }

  private static void takesTheExceptionPath() {
    RunDriver run = RunDriver
        .started(SignalGraphs.guarded(task("t"), closing("b", "t")));

    run.receive(closed());

    assertEquals(List.of("r-b"), run.refs());
    assertEquals(List.of("s:out", "t:b"), run.state().takenExits());
  }

  private static void consumesTheTokensOfTheSubprocess() {
    Graph inner = graph(
        List.of(node("is", NodeKind.START), split("p", "a", "b"), task("ta"),
            task("tb"), end("ie")),
        List.of(link("is", "p"), link("p", "a", "ta"), link("p", "b", "tb"),
            link("ta", "ie"), link("tb", "ie")));
    RunDriver run = RunDriver.started(
        MessageGraphs.guarded(subprocess("sp", inner), cancelling("sp")));
    assertEquals(List.of("sp", "sp/ta", "sp/tb"), run.refs());

    run.apply(cancelled("sp"));

    assertEquals(List.of("r-b"), run.refs());
  }

  private static void reachesEveryActivityThatListens() {
    Graph paths = SignalGraphs.parallel(List.of(task("t")),
        List.of(task("u")), List.of(task("v")));
    RunDriver run = RunDriver.started(SignalGraphs.withBoundary(
        SignalGraphs.withBoundary(paths, closing("bt", "t")),
        closing("bu", "u")));

    run.receive(closed());

    assertEquals(Set.of("r-bt", "r-bu", "v"), Set.copyOf(run.refs()));
    assertEquals(List.of(), run.effects().stream()
        .filter(RunEffect.ErrorThrown.class::isInstance).toList());
  }

  private static void runsTheHandlerManyTimes() {
    RunDriver run = RunDriver.started(
        SignalGraphs.guarded(task("t"), nonInterrupting(closing("b", "t"))));

    run.receive(closed()).receive(closed());

    assertEquals(List.of("t", "r-b", "r-b"), run.refs());
  }

  private static void cancelsEveryInstance() {
    RunDriver run = RunDriver.started(
        MessageGraphs.guarded(BoundaryGraphs.forEach("fe", 2),
            cancelling("fe")),
        BoundaryGraphs.listing("a", "b", "c"));
    assertEquals(List.of("fe", "fe"), run.refs());

    run.apply(cancelled("fe"));

    assertEquals(List.of("r-b"), run.refs());
    assertEquals(Map.of(), run.state().collections());
  }

  private static void keepsTheActivityOnEachTrigger() {
    Declarations both = new Declarations(List.of(), List.of(), List.of(),
        List.of(), SignalGraphs.declarations().signals(),
        MessageGraphs.declarations().messages());
    Graph drawing = ErrorGraphs.guarded(task("t"),
        nonInterrupting(cancelling("t")),
        nonInterrupting(closing("sinal", "t")),
        nonInterrupting(BoundaryGraphs.after("tempo", "t", "PT1H")))
        .withDeclarations(both);
    RunDriver run = RunDriver.started(drawing);

    run.apply(cancelled("t")).receive(closed())
        .apply(BoundaryGraphs.due("t", "tempo"));

    assertEquals(List.of("t", "r-b", "r-sinal", "r-tempo"), run.refs());
  }

  private static void consumesTheOccurrence() {
    RunDriver run = RunDriver
        .started(MessageGraphs.guarded(task("t"), cancelling("t")));

    run.apply(cancelled("t"));

    assertEquals(List.of("r-b"), run.refs());
    assertEquals(RunRefusal.NOT_ACTIONABLE, run.refuse(cancelled("t")));
  }

  private static void terminatesTheActivity() {
    RunDriver run = RunDriver
        .started(MessageGraphs.guarded(task("t"), cancelling("t")));
    String terminated = run.state().tokens().get(0).id();

    run.apply(cancelled("t"));

    assertEquals(List.of(), run.state().tokens().stream()
        .filter(token -> token.id().equals(terminated)).toList());
    assertEquals(List.of("r-b"), run.refs());
  }

  private static void generatesAParallelToken() {
    RunDriver run = RunDriver.started(
        MessageGraphs.guarded(task("t"), nonInterrupting(cancelling("t"))));
    String active = run.state().tokens().get(0).id();

    run.apply(cancelled("t"));

    assertEquals(active, run.state().tokens().get(0).id());
    assertEquals(List.of("t", "r-b"), run.refs());
  }

  /** O "para cada" do caminho da borda lê o que o escopo dele enxerga. */
  private static void handlesOutsideOfTheSubprocess() {
    Set<String> seen = new HashSet<>();
    ScriptedExpressions expressions = new ScriptedExpressions()
        .computing("lista", scope -> {
          seen.addAll(scope.steps().keySet());
          return new ExpressionEngine.Evaluated(List.of());
        });
    Node before = noted("antes");
    Graph inner = graph(
        List.of(node("is", NodeKind.START), noted("dentro"), task("t"),
            end("ie")),
        List.of(link("is", "dentro"), link("dentro", "t"), link("t", "ie")));
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), before, subprocess("sp", inner),
            closing("b", "sp"), BoundaryGraphs.forEach("fe", 1), end("e")),
        List.of(link("s", "antes"), link("antes", "sp"), link("sp", "e"),
            link("b", "fe"), link("fe", "e")))
        .withDeclarations(SignalGraphs.declarations());
    RunDriver run = RunDriver.started(drawing, expressions)
        .apply(complete("antes", Map.of("nota", "a")))
        .apply(complete("sp/dentro", Map.of("nota", "b")));

    run.receive(closed());

    assertTrue(seen.contains("antes"));
    assertFalse(seen.contains("dentro"));
    run.assertFinishedWith("Concluído");
  }

  private static Node noted(String id) {
    return withFields(task(id), field("nota", "text").withKey("nota"));
  }
}
