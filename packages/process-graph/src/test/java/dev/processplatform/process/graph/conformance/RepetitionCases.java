package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.conformance.ConformanceFixtures.chain;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.field;
import static dev.processplatform.process.graph.domain.model.RunGraphs.list;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunOpenSteps;
import dev.processplatform.process.graph.domain.model.RunProgress;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;

/**
 * Quantas instâncias de uma atividade que repete abrem de cada vez e o que
 * cada uma lê da repetição.
 */
final class RepetitionCases {

  private static final String EACH = "fe";
  private static final String ORDER = "pedido";
  private static final String ITEMS = "itens";
  private static final int MOST_AT_ONCE = 100;

  private RepetitionCases() {
  }

  static void opensAllAtOnceOrOneAtATime() {
    assertEquals(List.of(0, 1, 2), openIndexes(started(3, 3)));

    RunDriver sequential = started(3, 1);
    assertEquals(List.of(0), openIndexes(sequential));
    sequential.apply(complete(EACH));
    assertEquals(List.of(1), openIndexes(sequential));
    sequential.apply(complete(EACH));
    assertEquals(List.of(2), openIndexes(sequential));
  }

  static void readsTheAttributesOfTheWholeAndOfEachInstance() {
    RunDriver run = started(3, 2);
    assertEquals(Map.of(EACH, new RunProgress(0, 3)),
        RunProgress.of(run.plan(), run.state()));
    assertEquals(
        List.of(attributes("item 1", "1", "2", "0"),
            attributes("item 2", "2", "2", "0")),
        initialValues(run));

    run.apply(complete(EACH));

    assertEquals(Map.of(EACH, new RunProgress(1, 3)),
        RunProgress.of(run.plan(), run.state()));
    assertEquals(
        List.of(attributes("item 2", "2", "2", "1"),
            attributes("item 3", "3", "2", "1")),
        initialValues(run));
  }

  static void opensAHundredInstancesInTheSameStep() {
    RunDriver run = started(MOST_AT_ONCE, MOST_AT_ONCE);

    assertEquals(IntStream.range(0, MOST_AT_ONCE).boxed().toList(),
        openIndexes(run));
    assertEquals(MOST_AT_ONCE, run.effects().stream()
        .filter(RunEffect.StepOpened.class::isInstance).count());
  }

  private static Map<String, Object> attributes(String item, String number,
      String active, String completed) {
    return Map.of("item", item, "numero", number, "total", "3", "ativas",
        active, "concluidas", completed);
  }

  private static RunDriver started(int items, int maxConcurrency) {
    Node order = withFields(task(ORDER), list(ITEMS, "text").withKey(ITEMS));
    Node each = withFields(node(EACH, NodeKind.FOR_EACH)
        .with(NodeField.SOURCE, "etapas.pedido.itens")
        .with(NodeField.MAX_CONCURRENCY, (double) maxConcurrency),
        field("item", "text").withInitial("repeticao.item"),
        field("numero", "number").withInitial("repeticao.numero"),
        field("total", "number").withInitial("repeticao.total"),
        field("ativas", "number").withInitial("repeticao.ativas"),
        field("concluidas", "number").withInitial("repeticao.concluidas"));
    List<String> values = IntStream.rangeClosed(1, items)
        .mapToObj(number -> "item " + number).toList();
    return RunDriver.started(chain(order, each, task("after")))
        .apply(complete(ORDER, Map.of(ITEMS, values)));
  }

  private static List<RunOpenStep> open(RunDriver run) {
    return RunOpenSteps.of(run.plan(), run.state(),
        new ScriptedExpressions());
  }

  private static List<Integer> openIndexes(RunDriver run) {
    return open(run).stream().map(step -> step.item().index()).toList();
  }

  private static List<Map<String, Object>> initialValues(RunDriver run) {
    return open(run).stream().map(RunOpenStep::initialValues).toList();
  }
}
