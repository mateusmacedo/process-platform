package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.field;
import static dev.processplatform.process.graph.domain.model.RunGraphs.list;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

class RepetitionScopeTest {

  private static final Scope STEPS = new Scope(
      Map.of("pedido", Map.of("valor", 10.0)), Map.of());
  private static final String VALUE = "valor";

  @Test
  void givesTheItemItsNumberFromOneAndTheCountsAsDecimals() {
    RunCollection collection = RunCollection.of(List.of("a", "b", "c"))
        .opened("token-1").completed("token-1", Map.of()).opened("token-2")
        .opened("token-3");

    Scope scope = RepetitionScope.within(STEPS, collection, "token-3");

    assertEquals(Map.of("item", "c", "numero", 3.0, "total", 3.0, "criadas",
        3.0, "ativas", 2.0, "concluidas", 1.0), scope.repetition());
    assertEquals(STEPS.steps(), scope.steps());
  }

  @Test
  void leavesTheScopeOfAnActivityThatDoesNotRepeatAsItIs() {
    RunCollection collection = RunCollection.of(List.of("a"))
        .opened("token-1");

    assertSame(STEPS, RepetitionScope.within(STEPS, null, "token-1"));
    assertSame(STEPS, RepetitionScope.within(STEPS, collection, "token-9"));
  }

  @Test
  void theAttributesAreTheOnesThatAnItemReads() {
    assertEquals(RepetitionScope.ATTRIBUTES,
        new RepetitionScope("a", 1, 1, 1, 1, 0).values().keySet());
  }

  @Test
  void inSequenceOneIsActiveAndEachItemSeesTheOnesCompletedBeforeIt() {
    RunDriver run = reading("repeticao.ativas", 1);
    assertEquals(List.of("1"), initialValues(run));
    run.apply(complete("fe"));
    assertEquals(List.of("1"), initialValues(run));

    RunDriver counting = reading("repeticao.concluidas", 1);
    assertEquals(List.of("0"), initialValues(counting));
    counting.apply(complete("fe")).apply(complete("fe"));
    assertEquals(List.of("2"), initialValues(counting));
  }

  @Test
  void theCreatedOnesGrowAsTheItemsOpenAndTheTotalStays() {
    RunDriver created = reading("repeticao.criadas", 1);
    assertEquals(List.of("1"), initialValues(created));
    created.apply(complete("fe"));
    assertEquals(List.of("2"), initialValues(created));

    RunDriver total = reading("repeticao.total", 1);
    assertEquals(List.of("3"), initialValues(total));
    total.apply(complete("fe"));
    assertEquals(List.of("3"), initialValues(total));
  }

  @Test
  void theActiveOnesFallWhenNoOtherItemIsLeftToOpen() {
    RunDriver run = reading("repeticao.ativas", 3);
    assertEquals(List.of("3", "3", "3"), initialValues(run));

    run.apply(complete("fe"));
    assertEquals(List.of("2", "2"), initialValues(run));

    run.apply(complete("fe"));
    assertEquals(List.of("1"), initialValues(run));
  }

  @Test
  void aTaskThatDoesNotRepeatHasNoRepetitionToRead() {
    RunDriver run = RunDriver.started(around(withFields(task("t"),
        field(VALUE, "number").withInitial("repeticao.numero"))));

    assertEquals(List.of(Map.of()),
        RunOpenSteps.of(run.plan(), run.state(), new ScriptedExpressions())
            .stream().map(RunOpenStep::initialValues).toList());
  }

  private static RunDriver reading(String initial, int maxConcurrency) {
    Node order = withFields(task("pedido"),
        list("itens", "text").withKey("itens"));
    Node each = withFields(node("fe", NodeKind.FOR_EACH)
        .with(NodeField.SOURCE, "etapas.pedido.itens")
        .with(NodeField.MAX_CONCURRENCY, (double) maxConcurrency),
        field(VALUE, "number").withInitial(initial));
    return RunDriver
        .started(graph(
            List.of(node("s", NodeKind.START), order, each, end("e")),
            List.of(link("s", "pedido"), link("pedido", "fe"),
                link("fe", "e"))))
        .apply(complete("pedido", Map.of("itens", List.of("a", "b", "c"))));
  }

  private static List<Object> initialValues(RunDriver run) {
    return RunOpenSteps
        .of(run.plan(), run.state(), new ScriptedExpressions()).stream()
        .map(step -> step.initialValues().get(VALUE)).toList();
  }
}
