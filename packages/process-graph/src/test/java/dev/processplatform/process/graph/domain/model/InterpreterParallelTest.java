package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunDriver.choose;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunDriver.raise;
import static dev.processplatform.process.graph.domain.model.RunGraphs.automatic;
import static dev.processplatform.process.graph.domain.model.RunGraphs.branch;
import static dev.processplatform.process.graph.domain.model.RunGraphs.gateway;
import static dev.processplatform.process.graph.domain.model.RunGraphs.split;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class InterpreterParallelTest {

  @Test
  void aParallelSplitOpensEveryBranch() {
    RunDriver run = RunDriver.started(splitAndJoin(NodeKind.PARALLEL_JOIN));

    assertEquals(List.of("ta", "tb"), run.refs());
    assertEquals(List.of("s:out", "p:a", "p:b"), run.state().takenExits());
  }

  @Test
  void theJoinWaitsForEveryBranchBeforeGoingOn() {
    RunDriver run = RunDriver.started(splitAndJoin(NodeKind.PARALLEL_JOIN));

    run.apply(complete("tb"));
    assertEquals(List.of(new RunToken("token-1", "ta",
        RunToken.State.PENDING),
        new RunToken("token-3", "j", RunToken.State.WAITING)),
        run.state().tokens());

    run.apply(complete("ta"));
    run.assertFinishedWith("Concluído");
  }

  @Test
  void anActionOnAWaitingTokenIsRefused() {
    RunDriver run = RunDriver.started(splitAndJoin(NodeKind.PARALLEL_JOIN))
        .apply(complete("ta"));

    assertEquals(RunRefusal.NOT_ACTIONABLE, run.refuse(complete("j")));
    assertEquals(RunRefusal.NOT_ACTIONABLE, run.refuse(raise("j", "x")));
  }

  @Test
  void aMergeLetsEachArrivalThroughWithoutWaiting() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), split("p", "a", "b"), task("ta"),
            task("tb"), node("m", NodeKind.MERGE), task("next"), end("e")),
        List.of(link("s", "p"), link("p", "a", "ta"), link("p", "b", "tb"),
            link("ta", "m"), link("tb", "m"), link("m", "next"),
            link("next", "e")));

    RunDriver run = RunDriver.started(drawing).apply(complete("ta"))
        .apply(complete("tb"));

    assertEquals(List.of("next", "next"), run.refs());
    run.apply(complete("next")).apply(complete("next"));
    run.assertFinishedWith("Concluído");
  }

  @Test
  void anInclusiveJoinFiresWhenNoOtherTokenCanReachIt() {
    Node decision = automatic(gateway("p", NodeKind.INCLUSIVE_SPLIT,
        branch("a", "yes"), branch("b", "no")));
    ScriptedExpressions rules = new ScriptedExpressions()
        .returning("yes", true).returning("no", false);
    Graph drawing = joined(decision, NodeKind.INCLUSIVE_JOIN);

    RunDriver run = RunDriver.started(drawing, rules);
    assertEquals(List.of("ta"), run.refs());

    run.apply(complete("ta"));
    run.assertFinishedWith("Concluído");
  }

  @Test
  void joinsThatOnlyWaitForEachOtherFireTheOldestWait() {
    Node back = gateway("d", NodeKind.DECISION, branch("again", null),
        branch("done", null));
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), split("p", "a", "b"),
            node("j1", NodeKind.PARALLEL_JOIN),
            node("j2", NodeKind.PARALLEL_JOIN), back, end("e")),
        List.of(link("s", "p"), link("p", "a", "j1"), link("p", "b", "j2"),
            link("j1", "j2"), link("j2", "d"), link("d", "again", "j1"),
            link("d", "done", "e")));

    RunDriver run = RunDriver.started(drawing);

    assertEquals(List.of("d"), run.refs());
    assertEquals(List.of("s:out", "p:a", "p:b", "j1:out", "j2:out"),
        run.state().takenExits());
    run.apply(choose("d", "done"));
    run.assertFinishedWith("Concluído");
  }

  @Test
  void aTokenInsideASubprocessDoesNotHoldAJoinOutside() {
    Graph inner = TestGraphs.around(task("it"));
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), split("p", "a", "b"), task("ta"),
            RunGraphs.subprocess("sp", inner),
            node("j", NodeKind.PARALLEL_JOIN), task("after"), end("e")),
        List.of(link("s", "p"), link("p", "a", "ta"), link("p", "b", "sp"),
            link("ta", "j"), link("sp", "j"), link("j", "after"),
            link("after", "e")));

    RunDriver run = RunDriver.started(drawing).apply(complete("ta"));

    assertEquals(List.of("sp", "sp/it", "j"), run.refs());
    run.apply(complete("sp/it"));
    assertEquals(List.of("after"), run.refs());
  }

  private static Graph splitAndJoin(NodeKind join) {
    return joined(split("p", "a", "b"), join);
  }

  /** Início, a abertura, uma tarefa por ramo, a junção e o Fim. */
  private static Graph joined(Node opening, NodeKind join) {
    return graph(
        List.of(node("s", NodeKind.START), opening, task("ta"), task("tb"),
            node("j", join), end("e")),
        List.of(link("s", "p"), link("p", "a", "ta"), link("p", "b", "tb"),
            link("ta", "j"), link("tb", "j"), link("j", "e")));
  }
}
