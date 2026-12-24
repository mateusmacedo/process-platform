package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.conformance.ConformanceFixtures.recording;
import static dev.processplatform.process.graph.conformance.ConformanceFixtures.splitAndJoin;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunDriver.raise;
import static dev.processplatform.process.graph.domain.model.RunGraphs.branch;
import static dev.processplatform.process.graph.domain.model.RunGraphs.gateway;
import static dev.processplatform.process.graph.domain.model.RunGraphs.split;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunRefusal;
import dev.processplatform.process.graph.domain.model.RunToken;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;

final class ParallelGatewayCases {

  private ParallelGatewayCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("01:01-652",
            "O gateway paralelo abre um caminho por ramo",
            ParallelGatewayCases::opensOnePathPerBranch),
        new ConformanceCase("03:03-034",
            "O gateway segura a ficha na junção até o outro caminho chegar",
            ParallelGatewayCases::holdsTheTokenUntilTheOtherPathArrives),
        new ConformanceCase("03:03-035",
            "A abertura gera uma ficha por caminho e a junção faz delas uma",
            ParallelGatewayCases::generatesTokensAndConsumesThemIntoOne),
        new ConformanceCase("12:12-066",
            "A abertura paralela não avalia nenhuma condição",
            ParallelGatewayCases::opensEveryPathWithoutEvaluating),
        new ConformanceCase("12:12-073",
            "O gateway paralelo não tem exceção: a junção recusa o disparo",
            ParallelGatewayCases::refusesAnExceptionOnTheJoin),
        new ConformanceCase("12:12-074",
            "WCP-2, divisão paralela: os dois caminhos ficam ativos juntos",
            ParallelGatewayCases::keepsBothPathsActiveAtTheSameTime),
        new ConformanceCase("12:12-074",
            "WCP-3, sincronização: segue uma vez, em qualquer ordem de chegada",
            ParallelGatewayCases::synchronizesInAnyOrderOfArrival));
  }

  private static void opensOnePathPerBranch() {
    RunDriver run = RunDriver.started(synchronizedPaths());

    assertEquals(List.of("ta", "tb"), run.refs());
    assertEquals(List.of("s:out", "p:a", "p:b"), run.state().takenExits());
  }

  private static void holdsTheTokenUntilTheOtherPathArrives() {
    RunDriver run = RunDriver.started(synchronizedPaths());

    run.apply(complete("ta"));

    assertEquals(List.of("tb", "j"), run.refs());
    assertEquals(RunToken.State.WAITING,
        run.state().tokens().get(1).state());
  }

  private static void generatesTokensAndConsumesThemIntoOne() {
    RunDriver run = RunDriver.started(synchronizedPaths());
    List<String> generated = run.state().tokens().stream()
        .map(RunToken::id).distinct().toList();
    assertEquals(2, generated.size());

    run.apply(complete("ta")).apply(complete("tb"));

    assertEquals(List.of("after"), run.refs());
    assertFalse(generated.contains(run.state().tokens().get(0).id()));
  }

  private static void opensEveryPathWithoutEvaluating() {
    List<String> evaluated = new ArrayList<>();
    ScriptedExpressions rules = recording(new ScriptedExpressions(),
        evaluated, "never", false);
    Node opening = gateway("p", NodeKind.PARALLEL_SPLIT,
        branch("a", "never"), branch("b", "never"));

    RunDriver run = RunDriver.started(
        splitAndJoin(opening, NodeKind.PARALLEL_JOIN), rules);

    assertEquals(List.of("ta", "tb"), run.refs());
    assertEquals(List.of(), evaluated);
  }

  private static void refusesAnExceptionOnTheJoin() {
    RunDriver run = RunDriver.started(synchronizedPaths())
        .apply(complete("ta"));

    RunRefusal refusal = run.refuse(raise("j", "x"));

    assertEquals(RunRefusal.NOT_ACTIONABLE, refusal);
  }

  private static void keepsBothPathsActiveAtTheSameTime() {
    RunDriver run = RunDriver.started(synchronizedPaths());

    assertEquals(
        List.of(RunToken.State.PENDING, RunToken.State.PENDING),
        run.state().tokens().stream().map(RunToken::state).toList());
  }

  private static void synchronizesInAnyOrderOfArrival() {
    RunDriver run = RunDriver.started(synchronizedPaths());

    run.apply(complete("tb")).apply(complete("ta"));

    assertEquals(List.of("after"), run.refs());
  }

  private static Graph synchronizedPaths() {
    return splitAndJoin(split("p", "a", "b"), NodeKind.PARALLEL_JOIN);
  }
}
