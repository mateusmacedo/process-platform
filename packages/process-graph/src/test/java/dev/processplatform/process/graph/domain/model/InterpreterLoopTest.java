package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunDriver.choose;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.gateway;
import static dev.processplatform.process.graph.domain.model.RunGraphs.loop;
import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class InterpreterLoopTest {

  private static Node again(String id) {
    return gateway(id, NodeKind.DECISION, RunGraphs.branch("again", null),
        RunGraphs.branch("done", null));
  }

  private static Node limit(String id) {
    return node(id, NodeKind.END).with(NodeField.OUTCOME, "other")
        .with(NodeField.OUTCOME_LABEL, "Limite");
  }

  /**
   * Início, o Laço, a tarefa e a decisão que volta ao Laço ou segue ao Fim;
   * o limite atingido leva a outro Fim.
   */
  private static Graph rework(Node loop) {
    return graph(
        List.of(node("s", NodeKind.START), loop, task("t"), again("d"),
            end("e"), limit("x")),
        List.of(link("s", "l"), link("l", Ports.NEXT, "t"), link("t", "d"),
            link("d", "again", "l"), link("d", "done", "e"),
            link("l", Ports.EXHAUSTED, "x")));
  }

  private static RunDriver redo(RunDriver run, String task, String decision) {
    return run.apply(complete(task)).apply(choose(decision, "again"));
  }

  @Test
  void repeatsUpToTheMaximumCountingEachPass() {
    RunDriver run = RunDriver.started(rework(loop("l", 2)));

    assertEquals(new RunEffect.LoopPassed("l", "l", 1, 2, false),
        run.effect(RunEffect.LoopPassed.class));
    assertEquals(Map.of("l", new RunProgress(1, 2)),
        RunProgress.of(run.plan(), run.state()));

    redo(run, "t", "d");

    assertEquals(List.of("t"), run.refs());
    assertEquals(Map.of("l", 2), run.state().passes());
    assertEquals(List.of("s:out", "l:next", "t:out", "d:again"),
        run.state().takenExits());
  }

  @Test
  void leavesByTheLimitOnTheArrivalAfterTheMaximum() {
    RunDriver run = redo(redo(RunDriver.started(rework(loop("l", 2))), "t",
        "d"), "t", "d");

    assertEquals(new RunEffect.LoopPassed("l", "l", 3, 2, true),
        run.effect(RunEffect.LoopPassed.class));
    run.assertFinishedWith("Limite");
    assertEquals(Map.of(), run.state().passes());
  }

  @Test
  void countsAgainFromOneAfterTheLimit() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), loop("l", 1), task("t"),
            again("d"), task("esc"), end("e")),
        List.of(link("s", "l"), link("l", Ports.NEXT, "t"), link("t", "d"),
            link("d", "again", "l"), link("d", "done", "e"),
            link("l", Ports.EXHAUSTED, "esc"), link("esc", "l")));

    RunDriver run = redo(RunDriver.started(drawing), "t", "d");
    assertEquals(List.of("esc"), run.refs());

    run.apply(complete("esc"));

    assertEquals(List.of("t"), run.refs());
    assertEquals(Map.of("l", 1), run.state().passes());
  }

  @Test
  void anInnerLoopStartsOverOnEachTurnOfTheOuterOne() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), loop("o", 2), task("a"),
            loop("i", 2), task("b"), again("db"), again("da"), end("e"),
            limit("xo"), limit("xi")),
        List.of(link("s", "o"), link("o", Ports.NEXT, "a"), link("a", "i"),
            link("i", Ports.NEXT, "b"), link("b", "db"),
            link("db", "again", "i"), link("db", "done", "da"),
            link("da", "again", "o"), link("da", "done", "e"),
            link("o", Ports.EXHAUSTED, "xo"),
            link("i", Ports.EXHAUSTED, "xi")));

    RunDriver run = redo(RunDriver.started(drawing).apply(complete("a")),
        "b", "db");
    assertEquals(Map.of("o", 1, "i", 2), run.state().passes());

    run.apply(complete("b")).apply(choose("db", "done"))
        .apply(choose("da", "again")).apply(complete("a"));

    assertEquals(List.of("b"), run.refs());
    assertEquals(Map.of("o", 2, "i", 1), run.state().passes());
  }

  @Test
  void reenteringASubprocessStartsItsLoopsOver() {
    Graph inner = graph(
        List.of(node("s", NodeKind.START), loop("l", 3), task("t"),
            end("e")),
        List.of(link("s", "l"), link("l", Ports.NEXT, "t"), link("t", "e"),
            link("l", Ports.EXHAUSTED, "e")));
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), node("m", NodeKind.MERGE),
            subprocess("sp", inner), again("d"), end("e")),
        List.of(link("s", "m"), link("m", "sp"), link("sp", "d"),
            link("d", "again", "m"), link("d", "done", "e")));

    RunDriver run = RunDriver.started(drawing);
    assertEquals(Map.of("m", 1, "sp/l", 1), run.state().passes());

    run.apply(complete("sp/t")).apply(choose("d", "again"));

    assertEquals(Map.of("m", 2, "sp/l", 1), run.state().passes());
  }

  @Test
  void aLoopWithoutAValidMaximumLeavesByTheLimitAtOnce() {
    Node unbounded = node("l", NodeKind.LOOP).with(NodeField.MAX_PASSES,
        2.5);

    RunDriver run = RunDriver.started(rework(unbounded));

    assertEquals(new RunEffect.LoopPassed("l", "l", 1, 0, true),
        run.effect(RunEffect.LoopPassed.class));
    run.assertFinishedWith("Limite");
  }

  @Test
  void theProgressLeavesOutALoopThatIsNotInThePlan() {
    RunLevel plan = RunGraphs.plan(rework(loop("l", 2)));
    RunState state = new RunState(RunState.Status.RUNNING, List.of(), 1,
        List.of(), Map.of(), null, null, Map.of("ghost", 1, "l", 2));

    assertEquals(Map.of("l", new RunProgress(2, 2)),
        RunProgress.of(plan, state));
  }
}
