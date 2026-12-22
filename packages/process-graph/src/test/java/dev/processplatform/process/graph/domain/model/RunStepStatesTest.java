package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class RunStepStatesTest {

  @Test
  void showsTheStateOfEachStepForTheDiagram() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), RunGraphs.split("p", "a", "b"),
            task("ta"), RunGraphs.subprocess("sp", around(task("it"))),
            node("j", NodeKind.PARALLEL_JOIN), end("e"),
            node("lone", NodeKind.END)),
        List.of(link("s", "p"), link("p", "a", "ta"), link("p", "b", "sp"),
            link("ta", "j"), link("sp", "j"), link("j", "e")));
    RunDriver run = RunDriver.started(drawing).apply(complete("ta"));

    Map<String, RunStepStates.State> states = RunStepStates.of(run.plan(),
        run.state());

    assertEquals(Map.of("s", RunStepStates.State.DONE, "p",
        RunStepStates.State.DONE, "ta", RunStepStates.State.DONE,
        "sp/s", RunStepStates.State.DONE, "sp", RunStepStates.State.ACTIVE,
        "sp/it", RunStepStates.State.ACTIVE, "j",
        RunStepStates.State.WAITING), states);
  }

  @Test
  void aStepClosedByAnExceptionIsDoneAndOneLeftOpenIsActive() {
    Node closing = RunGraphs.exception("x", "h");
    Node aside = RunGraphs.exception("y", "k").with(NodeField.INTERRUPTING,
        false);
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), RunGraphs.split("p", "a", "b"),
            node("h", NodeKind.HUMAN_TASK), node("k", NodeKind.HUMAN_TASK),
            closing, aside, task("tx"), task("ty")),
        List.of(link("s", "p"), link("p", "a", "h"), link("p", "b", "k"),
            link("x", "tx"), link("y", "ty")));
    RunDriver run = RunDriver.started(drawing)
        .apply(RunDriver.raise("h", "x")).apply(RunDriver.raise("k", "y"));

    Map<String, RunStepStates.State> states = RunStepStates.of(run.plan(),
        run.state());

    assertEquals(RunStepStates.State.DONE, states.get("h"));
    assertEquals(RunStepStates.State.ACTIVE, states.get("k"));
  }
}
