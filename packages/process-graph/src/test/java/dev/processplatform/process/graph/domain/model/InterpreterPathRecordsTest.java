package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.PARALLEL;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.repeated;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.times;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.automatic;
import static dev.processplatform.process.graph.domain.model.RunGraphs.branch;
import static dev.processplatform.process.graph.domain.model.RunGraphs.field;
import static dev.processplatform.process.graph.domain.model.RunGraphs.gateway;
import static dev.processplatform.process.graph.domain.model.RunGraphs.loop;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Evaluated;

/**
 * O que a execução deixa registrado e o que ela perde, de que a explicação do
 * caminho depende.
 */
class InterpreterPathRecordsTest {

  private static final String CONDITION = "etapas.t.v > 10";
  private static final String STEP = "ht";
  private static final String NOTE = "nota";

  private static Graph revisited() {
    Node order = withFields(task("t"), field("v", "number").withKey("v"));
    Node decision = automatic(gateway("d", NodeKind.DECISION,
        branch("again", CONDITION), branch("done", null)))
        .with(NodeField.DEFAULT_BRANCH_ID, "done");
    return graph(
        List.of(node("s", NodeKind.START), loop("l", 3), order, decision,
            end("e"), end("x")),
        List.of(link("s", "l"), link("l", Ports.NEXT, "t"), link("t", "d"),
            link("d", "again", "l"), link("d", "done", "e"),
            link("l", Ports.EXHAUSTED, "x")));
  }

  private static RunDriver started() {
    ScriptedExpressions rules = new ScriptedExpressions().computing(CONDITION,
        scope -> new Evaluated(
            (Double) scope.steps().get("t").get("v") > 10));
    return RunDriver.started(revisited(), rules);
  }

  private static List<String> exitsOf(RunDriver run) {
    return run.effect(RunEffect.DecisionTaken.class).exits().stream()
        .map(RunEffect.ExitTaken::id).toList();
  }

  @Test
  void theNextPassageRewritesTheDataOfTheStep() {
    RunDriver run = started().apply(complete("t", Map.of("v", "20")));
    assertEquals(Map.of("v", 20.0), run.values("t"));

    run.apply(complete("t", Map.of("v", "5")));

    assertEquals(Map.of("v", 5.0), run.values("t"));
    assertEquals("Ramo done", run.state().data().get("d").exit());
  }

  @Test
  void eachPassageDecidesAgainAndTheTakenExitsDoNotRepeat() {
    RunDriver run = started().apply(complete("t", Map.of("v", "20")));
    assertEquals(List.of("again"), exitsOf(run));

    run.apply(complete("t", Map.of("v", "30")));
    assertEquals(List.of("again"), exitsOf(run));

    run.apply(complete("t", Map.of("v", "5")));
    assertEquals(List.of("done"), exitsOf(run));
    assertEquals(1,
        Collections.frequency(run.state().takenExits(), "d:again"));
    assertEquals(1,
        Collections.frequency(run.state().takenExits(), "d:done"));
  }

  @Test
  void theInstancesOfARepetitionShareTheAddressOfTheStep() {
    Node form = withFields(node(STEP, NodeKind.HUMAN_TASK),
        field(NOTE, "text").withKey(NOTE));
    RunDriver run = RunDriver.started(
        graph(
            List.of(node("s", NodeKind.START),
                repeated(form, times(PARALLEL, "3")), task("after")),
            List.of(link("s", STEP), link(STEP, "after"))),
        new ScriptedExpressions().returning("3", 3.0));

    assertEquals(List.of(STEP, STEP, STEP), run.refs());

    for (String note : List.of("a", "b", "c")) {
      run.apply(new RunEvent.Complete(STEP,
          run.state().tokens().get(0).id(), Map.of(NOTE, note), null));
    }

    assertEquals(List.of(STEP), run.state().data().keySet().stream()
        .filter(ref -> ref.startsWith(STEP)).toList());
    assertEquals(List.of("a", "b", "c"), run.values(STEP).get(NOTE));
  }

  @Test
  void theItemsOfAForEachShareTheAddressAndKeepAListByField() {
    Node order = withFields(task("pedido"),
        RunGraphs.list("itens", "text").withKey("itens"));
    Node each = withFields(node("fe", NodeKind.FOR_EACH)
        .with(NodeField.SOURCE, "etapas.pedido.itens")
        .with(NodeField.MAX_CONCURRENCY, 2.0),
        field(NOTE, "text").withKey(NOTE));
    RunDriver run = RunDriver
        .started(graph(
            List.of(node("s", NodeKind.START), order, each, end("e")),
            List.of(link("s", "pedido"), link("pedido", "fe"),
                link("fe", "e"))))
        .apply(complete("pedido", Map.of("itens", List.of("x", "y"))));

    assertEquals(List.of("fe", "fe"), run.refs());

    run.apply(complete("fe", Map.of(NOTE, "a")))
        .apply(complete("fe", Map.of(NOTE, "b")));

    assertEquals(List.of("fe"), run.state().data().keySet().stream()
        .filter(ref -> ref.startsWith("fe")).toList());
    assertEquals(List.of("a", "b"), run.values("fe").get(NOTE));
  }
}
