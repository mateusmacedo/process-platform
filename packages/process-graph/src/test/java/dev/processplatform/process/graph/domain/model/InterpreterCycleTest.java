package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunDriver.choose;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunDriver.raise;
import static dev.processplatform.process.graph.domain.model.RunGraphs.branch;
import static dev.processplatform.process.graph.domain.model.RunGraphs.exception;
import static dev.processplatform.process.graph.domain.model.RunGraphs.gateway;
import static dev.processplatform.process.graph.domain.model.RunGraphs.loop;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** O ciclo desenhado sem um Laço, com a volta por uma Convergência. */
class InterpreterCycleTest {

  private static final int LIMIT = LoopPasses.MAX;

  private static Node merge(String id) {
    return node(id, NodeKind.MERGE);
  }

  private static Node review(String id) {
    return gateway(id, NodeKind.DECISION, branch("rejected", null),
        branch("approved", null));
  }

  /** O pedido, a análise que reprova e volta ao pedido, e o Fim. */
  private static Graph rework() {
    return graph(
        List.of(node("s", NodeKind.START), merge("m"), task("t"),
            review("d"), end("e")),
        List.of(link("s", "m"), link("m", "t"), link("t", "d"),
            link("d", "rejected", "m"), link("d", "approved", "e")));
  }

  private static RunDriver reject(RunDriver run) {
    return run.apply(complete("t")).apply(choose("d", "rejected"));
  }

  private static RunDriver stoppedAtTheLimit(RunLevel plan) {
    RunDriver run = RunDriver.started(plan);
    for (int turn = 1; turn <= LIMIT; turn++) {
      reject(run);
    }
    return run;
  }

  @Test
  void goesBackWhenRejectedAndAheadWhenApproved() {
    RunDriver run = reject(RunDriver.started(rework()));

    assertEquals(List.of("t"), run.refs());
    assertEquals(Map.of("m", new RunProgress(2, LIMIT)),
        RunProgress.of(run.plan(), run.state()));

    run.apply(complete("t")).apply(choose("d", "approved"));

    run.assertFinishedWith("Concluído");
  }

  @Test
  void stopsAtTheMergeOnTheTurnAfterTheLimit() {
    RunDriver run = stoppedAtTheLimit(RunGraphs.plan(rework()));

    assertEquals(List.of("m"), run.refs());
    RunToken stopped = run.state().tokens().get(0);
    assertEquals(RunToken.State.FAILED, stopped.state());
    assertEquals(new RunEffect.CycleStopped("m", "m", stopped.id(), LIMIT),
        run.effect(RunEffect.CycleStopped.class));
    assertEquals(Map.of("m", LIMIT), run.state().passes());
  }

  @Test
  void repeatingStartsTheCountOverAndGoesOn() {
    RunDriver run = stoppedAtTheLimit(RunGraphs.plan(rework()));
    String stopped = run.state().tokens().get(0).id();

    run.apply(new RunEvent.Reopen("m", stopped));

    assertEquals(List.of("t"), run.refs());
    assertEquals(Map.of("m", 1), run.state().passes());
  }

  @Test
  void theStoppedMergeOnlyAcceptsToRepeat() {
    RunDriver run = stoppedAtTheLimit(RunGraphs.plan(rework()));

    assertEquals(RunRefusal.NOT_ACTIONABLE, run.refuse(complete("m")));
    assertEquals(RunRefusal.NOT_ACTIONABLE,
        run.refuse(new RunEvent.Skip("m", null, List.of(), null)));
  }

  @Test
  void aVersionOfAnEarlierSemanticsKeepsTurningWithoutCounting() {
    RunLevel third = RunLevel.of(rework(), PublishedGraphs.none(),
        new Semantics(3));

    RunDriver run = stoppedAtTheLimit(third);

    assertEquals(List.of("t"), run.refs());
    assertEquals(Map.of(), run.state().passes());
  }

  @Test
  void aCycleInWhichNothingWaitsStopsAtTheLimitAtOnce() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), merge("m1"), merge("m2")),
        List.of(link("s", "m1"), link("m1", "m2"), link("m2", "m1")));

    RunDriver run = RunDriver.started(drawing);

    assertEquals(List.of("m1"), run.refs());
    assertEquals(Map.of("m1", LIMIT), run.state().passes());
  }

  @Test
  void aMergeOutsideOfACycleDoesNotCount() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), merge("m"), task("t"), end("e")),
        List.of(link("s", "m"), link("m", "t"), link("t", "e")));

    RunDriver run = RunDriver.started(drawing);

    assertEquals(Map.of(), run.state().passes());
  }

  @Test
  void theExceptionOfAStepAlsoClosesACycle() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), merge("m"), task("t"),
            exception("x", "t"), end("e")),
        List.of(link("s", "m"), link("m", "t"), link("t", "e"),
            link("x", "m")));

    RunDriver run = RunDriver.started(drawing).apply(raise("t", "x"));

    assertEquals(List.of("t"), run.refs());
    assertEquals(Map.of("m", 2), run.state().passes());
  }

  /** O ciclo externo, com o interno entre "a" e "db". */
  private static Graph nested(Node outer, Node inner, Edge... ends) {
    List<Edge> links = new ArrayList<>(List.of(
        link("s", outer.id()), link("a", inner.id()), link("b", "db"),
        link("db", "rejected", inner.id()), link("db", "approved", "da"),
        link("da", "rejected", outer.id()), link("da", "approved", "e")));
    links.addAll(List.of(ends));
    return graph(
        List.of(node("s", NodeKind.START), outer, task("a"), inner,
            task("b"), review("db"), review("da"), end("e")),
        links);
  }

  /** Uma volta no interno e, depois, uma no externo, até a etapa "b". */
  private static RunDriver turnBoth(Graph drawing) {
    RunDriver run = RunDriver.started(drawing).apply(complete("a"))
        .apply(complete("b")).apply(choose("db", "rejected"));
    assertEquals(2, run.state().passes().get("i"));
    return run.apply(complete("b")).apply(choose("db", "approved"))
        .apply(choose("da", "rejected")).apply(complete("a"));
  }

  @Test
  void anInnerCycleStartsOverOnEachTurnOfTheOuterOne() {
    RunDriver run = turnBoth(nested(merge("o"), merge("i"), link("o", "a"),
        link("i", "b")));

    assertEquals(Map.of("o", 2, "i", 1), run.state().passes());
  }

  @Test
  void aCycleThatPassesThroughALoopIsLimitedOnlyByIt() {
    RunDriver run = turnBoth(nested(merge("o"), loop("i", 3), link("o", "a"),
        link("i", Ports.NEXT, "b"), link("i", Ports.EXHAUSTED, "e")));

    assertEquals(Map.of("i", 3), run.state().passes());
  }

  /** O ciclo externo com um caminho que passa pelo Laço e outro direto. */
  private static Graph loopOnOneOfThePaths() {
    Node pick = gateway("p", NodeKind.DECISION, branch("long", null),
        branch("short", null));
    return graph(
        List.of(node("s", NodeKind.START), merge("o"), pick, loop("i", 3),
            task("b"), review("db"), merge("m"), review("da"), end("e")),
        List.of(link("s", "o"), link("o", "p"), link("p", "long", "i"),
            link("p", "short", "m"), link("i", Ports.NEXT, "b"),
            link("i", Ports.EXHAUSTED, "e"), link("b", "db"),
            link("db", "rejected", "i"), link("db", "approved", "m"),
            link("m", "da"), link("da", "rejected", "o"),
            link("da", "approved", "e")));
  }

  @Test
  void anInnerLoopStartsOverOnEachTurnOfTheCycle() {
    RunDriver run = RunDriver.started(loopOnOneOfThePaths())
        .apply(choose("p", "long")).apply(complete("b"))
        .apply(choose("db", "rejected"));
    assertEquals(Map.of("o", 1, "i", 2), run.state().passes());

    run.apply(complete("b")).apply(choose("db", "approved"))
        .apply(choose("da", "rejected")).apply(choose("p", "long"));

    assertEquals(Map.of("o", 2, "i", 1), run.state().passes());
  }

  @Test
  void anInnerCycleStartsOverOnEachPassOfTheLoop() {
    RunDriver run = turnBoth(nested(loop("o", 3), merge("i"),
        link("o", Ports.NEXT, "a"), link("i", "b"),
        link("o", Ports.EXHAUSTED, "e")));

    assertEquals(Map.of("o", 2, "i", 1), run.state().passes());
  }
}
