package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class InterpreterForEachTest {

  /**
   * O pedido com a lista de itens, o "para cada" sobre ela, com o campo
   * {@code nota} no resultado de cada item, e o Fim.
   */
  private static Graph overItems(int maxConcurrency) {
    Node order = withFields(task("pedido"),
        RunGraphs.list("itens", "text").withKey("itens"));
    Node each = withFields(node("fe", NodeKind.FOR_EACH)
        .with(NodeField.SOURCE, " etapas.pedido.itens ")
        .with(NodeField.MAX_CONCURRENCY, (double) maxConcurrency),
        RunGraphs.field("nota", "number").withKey("nota"));
    return graph(List.of(node("s", NodeKind.START), order, each, end("e")),
        List.of(link("s", "pedido"), link("pedido", "fe"),
            link("fe", "e")));
  }

  private static RunDriver ordered(int maxConcurrency, List<String> items) {
    return RunDriver.started(overItems(maxConcurrency))
        .apply(complete("pedido", Map.of("itens", items)));
  }

  private static List<Integer> openItems(RunDriver run) {
    List<Integer> indexes = new ArrayList<>();
    for (RunOpenStep open : RunOpenSteps.of(run.plan(), run.state(),
        new ScriptedExpressions())) {
      indexes.add(open.item() == null ? null : open.item().index());
    }
    return indexes;
  }

  @Test
  void opensNoMoreItemsThanTheLimitAndTheNextOneWhenOneFinishes() {
    RunDriver run = ordered(2, List.of("a", "b", "c", "d", "e"));

    assertEquals(List.of("fe", "fe"), run.refs());
    assertEquals(List.of(0, 1), openItems(run));
    assertEquals(new RunOpenStep.Item(1, "b"), RunOpenSteps.of(run.plan(),
        run.state(), new ScriptedExpressions()).get(1).item());
    assertEquals(Map.of("fe", new RunProgress(0, 5)),
        RunProgress.of(run.plan(), run.state()));

    run.apply(complete("fe", Map.of("nota", "10")));

    assertEquals(List.of(1, 2), openItems(run));
    assertEquals(Map.of("fe", new RunProgress(1, 5)),
        RunProgress.of(run.plan(), run.state()));
  }

  @ParameterizedTest(name = "teto {0} abre {1}")
  @CsvSource({"100,100", "101,1"})
  void opensAHundredItemsAtOnceAndOneByOneAboveTheLimit(int maxConcurrency,
      int opened) {
    RunDriver run = ordered(maxConcurrency,
        Collections.nCopies(StepField.MAX_ITEMS, "a"));

    assertEquals(opened, openItems(run).size());
    assertEquals(Map.of("fe", new RunProgress(0, 100)),
        RunProgress.of(run.plan(), run.state()));
  }

  @Test
  void leavesEachFieldAsAListAlignedWithTheSourceAndNullWithoutValue() {
    RunDriver run = ordered(3, List.of("a", "b", "c"))
        .apply(complete("fe", Map.of("nota", "10")))
        .apply(complete("fe")).apply(complete("fe", Map.of("nota", 30)));

    run.assertFinishedWith("Concluído");
    assertEquals(Map.of("nota", Arrays.asList(10.0, null, 30.0)),
        run.values("fe"));
    assertEquals(Map.of(), run.state().collections());
  }

  @Test
  void aFieldNoItemFilledStaysAbsent() {
    RunDriver run = ordered(1, List.of("a")).apply(complete("fe"));

    run.assertFinishedWith("Concluído");
    assertEquals(Map.of(), run.values("fe"));
  }

  @Test
  void anEmptyListLeavesAtOnce() {
    RunDriver run = ordered(2, List.of());

    run.assertFinishedWith("Concluído");
    assertEquals(Map.of(), run.values("fe"));
  }

  @Test
  void aForEachWithoutSourceLeavesAtOnce() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), node("fe", NodeKind.FOR_EACH),
            end("e")),
        List.of(link("s", "fe"), link("fe", "e")));

    RunDriver.started(drawing).assertFinishedWith("Concluído");
  }

  @Test
  void refusesAnItemValueOutsideTheTypeOfTheField() {
    RunDriver run = ordered(2, List.of("a", "b"));

    RunRefusal refusal = run.refuse(complete("fe", Map.of("nota", "dez")));

    assertEquals("invalid-fields", refusal.code());
    assertEquals(List.of(0, 1), openItems(run));
  }

  @Test
  void anItemWithoutAValidLimitOpensOneAtATime() {
    Node each = node("fe", NodeKind.FOR_EACH).with(NodeField.SOURCE,
        "etapas.pedido.itens");

    assertEquals(1, RunGraphs.plan(TestGraphs.around(each)).step("fe")
        .orElseThrow().maxConcurrency());
    assertNull(RunGraphs.plan(TestGraphs.around(task("t"))).step("t")
        .orElseThrow().source());
  }
}
