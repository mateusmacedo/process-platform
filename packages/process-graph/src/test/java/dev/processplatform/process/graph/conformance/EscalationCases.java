package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.domain.model.EscalationGraphs.catching;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.escalatingEndSubprocess;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.escalatingSubprocess;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.nonInterrupting;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.throwing;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunState;

final class EscalationCases {

  private EscalationCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("10:10-011",
            "A escalação sobe até o escopo mais interno capaz de capturá-la",
            EscalationCases::reachesTheInnermostScopeThatCatches),
        new ConformanceCase("10:10-013",
            "A escalação não é crítica e o caminho que a lançou segue",
            EscalationCases::goesOnWhereItWasThrown),
        new ConformanceCase("10:10-014",
            "A escalação sem captura fica não resolvida",
            EscalationCases::staysUnresolvedWithoutCatch),
        new ConformanceCase("10:10-161",
            "O fim de escalação não afeta os outros caminhos ativos",
            EscalationCases::leavesTheOtherPathsRunning),
        new ConformanceCase("10:10-162",
            "A borda da atividade envolvente mais próxima captura, pelo código "
                + "ou sem código",
            EscalationCases::isCaughtByTheNearestEnclosingActivity),
        new ConformanceCase("10:10-163",
            "Sem captura na hierarquia, a escalação é registrada e a instância "
                + "segue até o fim",
            EscalationCases::completesAfterAnUncaughtEscalation));
  }

  /** O subprocesso "sp" dentro do subprocesso "outer". */
  private static Node nested(Node... innerBoundaries) {
    Graph middle = guarded(escalatingSubprocess("atraso"), innerBoundaries);
    return subprocess("outer", middle);
  }

  private static void reachesTheInnermostScopeThatCatches() {
    RunDriver run = RunDriver.started(guarded(nested(),
        catching("o", "outer", "atraso")));

    run.apply(complete("outer/sp/t1"));

    assertEquals(List.of("r-o"), run.refs());
    assertEquals("outer",
        run.effect(RunEffect.EscalationCaught.class).step());
  }

  private static void goesOnWhereItWasThrown() {
    RunDriver run = RunDriver.started(guarded(escalatingSubprocess("atraso"),
        nonInterrupting(catching("b", "sp", "atraso"))));

    run.apply(complete("sp/t1"));

    assertEquals(Set.of("sp", "sp/t3", "r-b"), Set.copyOf(run.refs()));
  }

  private static void staysUnresolvedWithoutCatch() {
    RunDriver run = RunDriver
        .started(guarded(escalatingSubprocess("atraso")));

    run.apply(complete("sp/t1"));

    assertEquals("sp/x",
        run.effect(RunEffect.EscalationUnresolved.class).step());
    assertEquals(Set.of("sp", "sp/t3"), Set.copyOf(run.refs()));
  }

  private static void leavesTheOtherPathsRunning() {
    RunDriver run = RunDriver
        .started(guarded(escalatingEndSubprocess("atraso")));

    run.apply(complete("sp/t1"));

    assertEquals(List.of("sp/t2"),
        run.refs().stream().filter(ref -> ref.startsWith("sp/")).toList());
  }

  private static void isCaughtByTheNearestEnclosingActivity() {
    RunDriver run = RunDriver.started(guarded(
        nested(nonInterrupting(catching("i", "sp", null))),
        catching("o", "outer", "atraso")));

    run.apply(complete("outer/sp/t1"));

    assertEquals("outer/sp",
        run.effect(RunEffect.EscalationCaught.class).step());
    assertEquals(true, run.refs().contains("outer/r-i"));
  }

  private static void completesAfterAnUncaughtEscalation() {
    Graph inner = graph(
        List.of(node("is", NodeKind.START),
            throwing("x", NodeKind.END, "atraso")),
        List.of(link("is", "x")));
    RunDriver run = RunDriver.started(guarded(subprocess("sp", inner)));

    assertEquals("sp/x",
        run.effect(RunEffect.EscalationUnresolved.class).step());

    run.apply(complete("after"));

    assertEquals(RunState.Status.COMPLETED, run.state().status());
  }
}
