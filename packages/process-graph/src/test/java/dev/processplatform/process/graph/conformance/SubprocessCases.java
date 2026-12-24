package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.conformance.ConformanceFixtures.chain;
import static dev.processplatform.process.graph.conformance.ConformanceFixtures.splitAndJoin;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunDriver.raise;
import static dev.processplatform.process.graph.domain.model.RunGraphs.exception;
import static dev.processplatform.process.graph.domain.model.RunGraphs.split;
import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunToken;

final class SubprocessCases {

  private SubprocessCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("08:08-205",
            "Dentro do subprocesso, os elementos agem como num processo",
            SubprocessCases::runsTheInnerElementsAsAProcess),
        new ConformanceCase("08:08-206",
            "O subprocesso só é instanciado quando a ficha chega a ele",
            SubprocessCases::instantiatesItOnlyWhenATokenArrives),
        new ConformanceCase("08:08-210",
            "O subprocesso conclui quando não resta ficha ativa dentro dele",
            SubprocessCases::concludesWhenNoTokenIsLeftInside),
        new ConformanceCase("11:11-131",
            "Os escopos se aninham, cada um com o fluxo que a ativação inicia",
            SubprocessCases::nestsTheScopes),
        new ConformanceCase("11:11-137",
            "Interromper o escopo para as fichas de dentro dele",
            SubprocessCases::stopsTheTokensOfTheInterruptedScope));
  }

  private static void runsTheInnerElementsAsAProcess() {
    Graph inner = splitAndJoin(split("p", "a", "b"), NodeKind.PARALLEL_JOIN);
    RunDriver run = RunDriver.started(chain(subprocess("sp", inner)));
    assertEquals(List.of("sp", "sp/ta", "sp/tb"), run.refs());

    run.apply(complete("sp/ta")).apply(complete("sp/tb"));
    assertEquals(List.of("sp", "sp/after"), run.refs());

    run.apply(complete("sp/after"));
    run.assertFinishedWith("Concluído");
  }

  private static void instantiatesItOnlyWhenATokenArrives() {
    RunDriver run = RunDriver.started(
        chain(task("a"), subprocess("sp", chain(task("it")))));
    assertFalse(run.effects().stream()
        .anyMatch(RunEffect.SubprocessEntered.class::isInstance));

    run.apply(complete("a"));

    assertEquals("sp",
        run.effect(RunEffect.SubprocessEntered.class).step());
    assertEquals(List.of("sp", "sp/it"), run.refs());
  }

  private static void concludesWhenNoTokenIsLeftInside() {
    RunDriver run = RunDriver.started(
        chain(subprocess("sp", twoEnds()), task("after")));

    run.apply(complete("sp/ta"));
    assertEquals(List.of("sp", "sp/tb"), run.refs());

    run.apply(complete("sp/tb"));
    assertTrue(run.effects().stream()
        .anyMatch(RunEffect.SubprocessFinished.class::isInstance));
    assertEquals(List.of("after"), run.refs());
  }

  private static void nestsTheScopes() {
    Graph inner = chain(task("t"));
    Graph middle = chain(subprocess("inner", inner));

    RunDriver run = RunDriver.started(chain(subprocess("outer", middle)));

    assertEquals(List.of("outer", "outer/inner", "outer/inner/t"),
        run.refs());
    assertEquals(
        List.of(RunToken.State.SCOPE, RunToken.State.SCOPE,
            RunToken.State.PENDING),
        run.state().tokens().stream().map(RunToken::state).toList());
  }

  private static void stopsTheTokensOfTheInterruptedScope() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), subprocess("sp", twoEnds()),
            exception("x", "sp"), task("after"), task("late"), end("e")),
        List.of(link("s", "sp"), link("sp", "after"), link("after", "e"),
            link("x", "late"), link("late", "e")));
    RunDriver run = RunDriver.started(drawing);

    run.apply(raise("sp", "x"));

    assertEquals(List.of("late"), run.refs());
  }

  private static Graph twoEnds() {
    return graph(
        List.of(node("s", NodeKind.START), split("p", "a", "b"), task("ta"),
            task("tb"), end("ea"), end("eb")),
        List.of(link("s", "p"), link("p", "a", "ta"), link("p", "b", "tb"),
            link("ta", "ea"), link("tb", "eb")));
  }
}
