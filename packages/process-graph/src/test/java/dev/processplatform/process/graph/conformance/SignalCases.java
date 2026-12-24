package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.SignalDeliveries.THROWER;
import static dev.processplatform.process.graph.domain.model.SignalDeliveries.assertSameDelivery;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.awaiting;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.catching;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.parallel;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.throwing;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.waiting;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.withBoundary;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.wrapping;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.RunRefusal;
import dev.processplatform.process.graph.domain.model.RunSignal;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.process.graph.domain.model.SignalGraphs;

final class SignalCases {

  private SignalCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("10:10-007",
            "O gatilho publicado é recebido por capturas de qualquer escopo",
            SignalCases::reachesACatchInAnotherScope),
        new ConformanceCase("10:10-007",
            "O sinal vindo de fora age como o lançado na execução: a borda de "
                + "fora vale antes da espera de dentro",
            SignalCases::interruptsTheOuterScopeFromAnyOrigin),
        new ConformanceCase("10:10-009",
            "O sinal é difundido a todas as capturas da instância",
            SignalCases::reachesEveryCatch),
        new ConformanceCase("10:10-009",
            "O sinal vindo de outro processo chega a todas as capturas, como o "
                + "lançado na execução",
            SignalCases::reachesEveryCatchFromAnyOrigin),
        new ConformanceCase("10:10-220",
            "O sinal tem origem e nenhum alvo: sem quem escute, o caminho "
                + "segue",
            SignalCases::goesOnWithoutListener),
        new ConformanceCase("10:10-220",
            "O sinal vindo de fora sem quem escute não muda a execução",
            SignalCases::ignoresASignalFromOutsideWithoutListener),
        new ConformanceCase("10:10-222",
            "O sinal interrompe uma atividade pela conclusão de outra, sem ser "
                + "um erro",
            SignalCases::interruptsAnotherActivity),
        new ConformanceCase("10:10-222",
            "A borda de dentro que não interrompe captura o sinal antes de a "
                + "de fora interromper, qualquer que seja a origem",
            SignalCases::catchesInsideBeforeInterruptingOutside));
  }

  private static void reachesACatchInAnotherScope() {
    RunDriver run = RunDriver.started(parallel(
        List.of(RunGraphs.task("t1"),
            throwing("x", NodeKind.END, "fechado")),
        List.of(wrapping("sp", waiting("w", "fechado")))));

    run.apply(complete("t1"));

    assertEquals(RunState.Status.COMPLETED, run.state().status());
  }

  private static void interruptsTheOuterScopeFromAnyOrigin() {
    Graph drawn = withBoundary(
        parallel(THROWER, List.of(wrapping("sp", waiting("w", "parada")))),
        catching("b", "sp", "parada"));

    assertSameDelivery(drawn, List.of("r-b"));
  }

  private static void reachesEveryCatch() {
    RunDriver run = RunDriver.started(parallel(
        List.of(RunGraphs.task("t1"),
            throwing("x", NodeKind.END, "fechado")),
        List.of(waiting("w1", "fechado"), RunGraphs.task("n1")),
        List.of(waiting("w2", "fechado"), RunGraphs.task("n2"))));

    run.apply(complete("t1"));

    assertEquals(Set.of("n1", "n2"), Set.copyOf(run.refs()));
  }

  private static void reachesEveryCatchFromAnyOrigin() {
    Graph drawn = parallel(THROWER,
        List.of(waiting("w1", "parada"), RunGraphs.task("n1")),
        List.of(waiting("w2", "parada"), RunGraphs.task("n2")));

    assertSameDelivery(drawn, List.of("n1", "n2"));
  }

  private static void goesOnWithoutListener() {
    Graph drawn = graph(
        List.of(node("s", NodeKind.START),
            throwing("x", NodeKind.THROW_EVENT, "fechado"),
            waiting("w", "fechado"), end("e")),
        List.of(link("s", "x"), link("x", "w"),
            link("w", Ports.RECEIVED, "e")))
        .withDeclarations(SignalGraphs.declarations());

    RunDriver run = RunDriver.started(drawn);

    assertEquals(SignalGraphs.CLOSED,
        run.effect(RunEffect.SignalThrown.class).signalName());
    assertEquals(List.of("w"), run.refs());
  }

  private static void ignoresASignalFromOutsideWithoutListener() {
    RunDriver run = RunDriver.started(awaiting(waiting("w", "fechado")));

    assertEquals(RunRefusal.NOT_ACTIONABLE,
        run.refuse(new RunSignal(SignalGraphs.STOP, Map.of())));
    assertEquals(List.of("w"), run.refs());
  }

  private static void interruptsAnotherActivity() {
    Node work = wrapping("sp", RunGraphs.task("t2"));
    RunDriver run = RunDriver.started(withBoundary(
        parallel(List.of(RunGraphs.task("t1"),
            throwing("x", NodeKind.END, "fechado")), List.of(work)),
        catching("b", "sp", "fechado")));

    run.apply(complete("t1"));

    assertEquals(List.of("r-b"), run.refs());
    assertEquals("sp", run.effect(RunEffect.SignalCaught.class).step());
  }

  private static void catchesInsideBeforeInterruptingOutside() {
    Node inner = RunGraphs.subprocess("sp", guarded(RunGraphs.task("t2"),
        catching("in", "t2", "parada").with(NodeField.INTERRUPTING, false)));
    Graph drawn = withBoundary(parallel(THROWER, List.of(inner)),
        catching("b", "sp", "parada"));

    RunDriver receiver = assertSameDelivery(drawn, List.of("r-b"));

    assertEquals("in",
        receiver.effect(RunEffect.SignalCaught.class).exception());
  }
}
