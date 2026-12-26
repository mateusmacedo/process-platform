package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.field;
import static dev.processplatform.process.graph.domain.model.RunGraphs.hours;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.in.engine.TaskBriefView.DataFieldView;
import dev.processplatform.run.worker.adapters.in.engine.TaskBriefView.DataStepView;
import dev.processplatform.run.worker.adapters.in.engine.TaskBriefView.DataView;

/**
 * O que a tarefa humana leva à pessoa no workflow: a apresentação do desenho
 * e os dados do escopo dela, só nas versões da semântica 4 em diante.
 */
class InterpreterWorkflowBriefTest {

  private static final String RUN = "r-1";
  private static final Duration PAST_THE_DUE_IN = Duration.ofHours(3);
  private static final String INCOMPLETE = "Apresentação incompleta";

  /** A etapa "pedido", que recolhe o item, e a tarefa humana dada. */
  private static Graph orderThen(Node human) {
    Node order = withFields(task("pedido"),
        field("item", "text").withKey("item"));
    return graph(
        List.of(node("s", NodeKind.START), order, human, end("e")),
        List.of(link("s", "pedido"), link("pedido", human.id()),
            link(human.id(), "e")));
  }

  private static Node human() {
    return node("h", NodeKind.HUMAN_TASK);
  }

  private static StepOpened openedBy(Projection projection) {
    return projection.effects().stream().filter(StepOpened.class::isInstance)
        .map(StepOpened.class::cast).findFirst().orElseThrow();
  }

  private static IncidentOpened incidentOf(Projection projection) {
    return projection.effects().stream()
        .filter(IncidentOpened.class::isInstance)
        .map(IncidentOpened.class::cast).findFirst().orElseThrow();
  }

  /** A tarefa humana aberta depois do pedido de papel. */
  private static StepOpened afterTheOrder(WorkflowRig rig) {
    RunWorkflow workflow = rig.start(RUN, List.of());
    StepOpened order = openedBy(rig.activities().nextProjection());
    workflow.decide(new DecisionInput("e-1", RUN + "." + order.activation(),
        order.activation(), order.step(), DecisionInput.COMPLETE, List.of(),
        Map.of("item", "Papel"), null, null));
    return openedBy(rig.activities().nextProjection());
  }

  @Test
  void theTaskOpensWithThePresentationAndTheDataInScope() {
    Graph drawing = orderThen(human()
        .with(NodeField.SUBJECT, "'Compra de ' + etapas.pedido.item")
        .with(NodeField.PRIORITY, "2")
        .with(NodeField.INSTRUCTIONS, "Confira o item")
        .with(NodeField.EXPECTED_RESULT, "Item conferido"));

    try (WorkflowRig rig = WorkflowRig.of(drawing, Semantics.CURRENT)) {
      StepOpened opened = afterTheOrder(rig);

      assertEquals(new TaskBriefView("Compra de Papel", 2, "Confira o item",
          "Item conferido",
          new DataView(List.of(),
              List.of(new DataStepView("pedido", "pedido",
                  List.of(new DataFieldView("item", "Campo item", "text",
                      null, List.of(), "Papel")))),
              0)),
          opened.form().brief());
    }
  }

  @Test
  void theVersionOfAnEarlierSemanticsOpensAsBefore() {
    Graph drawing = orderThen(human().with(NodeField.PRIORITY, "2")
        .with(NodeField.INSTRUCTIONS, "Confira o item"));

    try (WorkflowRig rig = WorkflowRig.of(drawing, new Semantics(3))) {
      assertNull(afterTheOrder(rig).form().brief());
    }
  }

  @Test
  void theIncidentOfTheExpiredTaskKeepsOnlyTheForm() {
    Graph drawing = orderThen(human()
        .with(NodeField.INSTRUCTIONS, "Confira o item")
        .with(NodeField.DUE_IN, hours(2))
        .with(NodeField.ON_EXPIRY, "open-incident"));

    try (WorkflowRig rig = WorkflowRig.of(drawing, Semantics.CURRENT)) {
      StepOpened opened = afterTheOrder(rig);
      rig.environment().sleep(PAST_THE_DUE_IN);
      IncidentOpened incident = incidentOf(rig.activities().nextProjection());

      assertEquals("Confira o item", opened.form().brief().instructions());
      assertNull(incident.form().brief());
    }
  }

  @Test
  void theOrdinaryStepOpensAsBefore() {
    try (WorkflowRig rig = WorkflowRig.of(orderThen(human()),
        Semantics.CURRENT)) {
      rig.start(RUN, List.of());

      assertNull(
          openedBy(rig.activities().nextProjection()).form().brief());
    }
  }

  @Test
  void whatIsNotComputedOpensWithTheDefaultAndALineWithoutTheValue() {
    Graph drawing = orderThen(human()
        .with(NodeField.SUBJECT, "etapas.pedido.nada")
        .with(NodeField.PRIORITY, "etapas.pedido.item"));

    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.of(drawing, Semantics.CURRENT)) {
      TaskBriefView brief = afterTheOrder(rig).form().brief();
      List<String> lines = log.messagesStartingWith(INCOMPLETE);

      assertNull(brief.subject());
      assertNull(brief.priority());
      assertEquals(2, lines.size());
      assertEquals("Apresentação incompleta run=r-1 etapa=h campo=priority"
          + " motivo=o resultado precisa ser um número inteiro de 0 a 10",
          lines.get(1));
      assertFalse(lines.toString().contains("Papel"), lines.toString());
    }
  }
}
