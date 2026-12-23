package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;

class UncheckedFieldsWorkflowTest {

  private static Graph orderThenItems() {
    Node order = withFields(task("pedido"),
        RunGraphs.list("itens", "text").withKey("itens"),
        RunGraphs.field("cnpj", "text").withKey("documento"));
    Node each = withFields(node("fe", NodeKind.FOR_EACH)
        .with(NodeField.SOURCE, "etapas.pedido.itens")
        .with(NodeField.MAX_CONCURRENCY, 2d),
        RunGraphs.field("nota", "text").withKey("observacao"));
    return graph(List.of(node("s", NodeKind.START), order, each, end("e")),
        List.of(link("s", "pedido"), link("pedido", "fe"), link("fe", "e")));
  }

  private static DecisionInput complete(StepOpened opened, String step,
      Map<String, Object> values, List<String> unchecked) {
    return new DecisionInput("e-" + opened.activation(),
        "r-1." + opened.activation(), opened.activation(), step,
        DecisionInput.COMPLETE, List.of(), values, null, null, unchecked);
  }

  private static List<StepOpened> openedBy(Projection projection) {
    return projection.effects().stream().filter(StepOpened.class::isInstance)
        .map(StepOpened.class::cast).toList();
  }

  @Test
  void theUncheckedFieldsReachTheDataByKeyAndTheItemsAreJoined() {
    try (WorkflowRig rig = WorkflowRig.of(orderThenItems())) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened order = openedBy(rig.activities().nextProjection()).get(0);

      workflow.decide(complete(order, "pedido",
          Map.of("itens", List.of("a", "b"), "cnpj", "1"), List.of("cnpj")));
      Projection items = rig.activities().nextProjection();
      List<StepOpened> opened = openedBy(items);
      workflow.decide(complete(opened.get(0), "fe", Map.of("nota", "x"),
          List.of("nota")));
      rig.activities().nextProjection();
      workflow.decide(complete(opened.get(1), "fe", Map.of("nota", "y"),
          List.of()));
      Projection last = rig.activities().nextProjection();

      assertEquals(List.of("documento"),
          items.steps().data().get("pedido").uncheckedFields());
      assertEquals(List.of("documento"),
          last.steps().data().get("pedido").uncheckedFields());
      assertEquals(List.of("observacao"),
          last.steps().data().get("fe").uncheckedFields());
    }
  }

  private static Graph itemsWithANote() {
    Node order = withFields(task("pedido"),
        RunGraphs.list("itens", "text").withKey("itens"));
    Node each = withFields(node("fe", NodeKind.FOR_EACH)
        .with(NodeField.SOURCE, "etapas.pedido.itens")
        .with(NodeField.MAX_CONCURRENCY, 2d),
        RunGraphs.field("nota", "text").withKey("observacao"));
    Node aside = RunGraphs.exception("aviso", "fe")
        .with(NodeField.INTERRUPTING, false);
    return graph(
        List.of(node("s", NodeKind.START), order, each, aside, task("tratar"),
            end("e"), end("e2")),
        List.of(link("s", "pedido"), link("pedido", "fe"), link("fe", "e"),
            link("aviso", "tratar"), link("tratar", "e2")));
  }

  @Test
  void anExceptionThatDoesNotInterruptKeepsTheMarksOfTheItems() {
    try (WorkflowRig rig = WorkflowRig.of(itemsWithANote())) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened order = openedBy(rig.activities().nextProjection()).get(0);
      workflow.decide(complete(order, "pedido",
          Map.of("itens", List.of("a", "b")), List.of()));
      List<StepOpened> opened = openedBy(rig.activities().nextProjection());

      workflow.decide(complete(opened.get(0), "fe", Map.of("nota", "x"),
          List.of("nota")));
      rig.activities().nextProjection();
      workflow.decide(new DecisionInput("e-raise",
          "r-1." + opened.get(1).activation(), opened.get(1).activation(), "fe",
          DecisionInput.RAISE, List.of(), Map.of(), null, "aviso"));
      rig.activities().nextProjection();
      workflow.decide(complete(opened.get(1), "fe", Map.of("nota", "y"),
          List.of()));
      Projection last = rig.activities().nextProjection();

      assertEquals(List.of("observacao"),
          last.steps().data().get("fe").uncheckedFields());
    }
  }
}
