package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.SEQUENTIAL;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.repeated;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.times;
import static dev.processplatform.process.graph.domain.model.RunGraphs.hours;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentOpened;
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

  private static Node expiring(Node attended) {
    return attended.with(NodeField.DUE_IN, hours(2))
        .with(NodeField.ON_EXPIRY, "open-incident");
  }

  /** A tarefa "h" com o documento e o grupo dos sócios, que vence. */
  private static Graph expiringWithAGroup() {
    StepField partners = RunGraphs.field("socios", StepField.GROUP)
        .withFields(List.of(RunGraphs.field("doc", StepField.TEXT)))
        .withKey("partners");
    Node human = expiring(withFields(node("h", NodeKind.HUMAN_TASK),
        RunGraphs.field("cnpj", "text").withKey("documento"), partners));
    return graph(List.of(node("s", NodeKind.START), human, task("after"),
        end("e")),
        List.of(link("s", "h"), link("h", "after"), link("after", "e")));
  }

  private static IncidentOpened incidentOf(Projection projection) {
    return projection.effects().stream()
        .filter(IncidentOpened.class::isInstance)
        .map(IncidentOpened.class::cast).findFirst().orElseThrow();
  }

  private static ResolutionInput resolution(IncidentOpened incident,
      String kind, Map<String, Object> values, List<String> unchecked) {
    return new ResolutionInput("d-" + incident.incident(),
        incident.incident(), incident.activation(), kind, null, values, null,
        null, null, unchecked);
  }

  private static Map<String, Object> answers() {
    return Map.of("cnpj", "1", "socios", List.of(Map.of("doc", "2")));
  }

  private static Graph sequentialRepetition() {
    Node human = expiring(repeated(
        withFields(node("h", NodeKind.HUMAN_TASK),
            RunGraphs.field("nota", "text").withKey("observacao"),
            RunGraphs.field("cep", "text").withKey("postal")),
        times(SEQUENTIAL, "2")));
    return graph(List.of(node("s", NodeKind.START), human, task("after"),
        end("e")),
        List.of(link("s", "h"), link("h", "after"), link("after", "e")));
  }

  /**
   * A primeira volta conclui sem a conferência da "nota", e a segunda para no
   * incidente do prazo.
   */
  private static IncidentOpened stoppedAtTheSecondRound(WorkflowRig rig,
      RunWorkflow workflow) {
    StepOpened first = openedBy(rig.activities().nextProjection()).get(0);
    workflow.decide(complete(first, "h", Map.of("nota", "x", "cep", "y"),
        List.of("nota")));
    rig.activities().nextProjection();
    rig.environment().sleep(Duration.ofHours(3));
    return incidentOf(rig.activities().nextProjection());
  }

  @Test
  void theConfirmationOfAnIncidentMarksTheFieldAndTheCell() {
    try (WorkflowRig rig = WorkflowRig.of(expiringWithAGroup())) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      rig.activities().nextProjection();
      rig.environment().sleep(Duration.ofHours(3));
      IncidentOpened incident = incidentOf(rig.activities().nextProjection());

      workflow.resolveIncident(resolution(incident, ResolutionInput.CONFIRM,
          answers(), List.of("cnpj", "socios/1/doc")));
      Projection confirmed = rig.activities().nextProjection();

      assertEquals(List.of("documento", "partners/1/doc"),
          confirmed.steps().data().get("h").uncheckedFields());
    }
  }

  @Test
  void theDecisionOfATaskMarksTheUncheckedCell() {
    try (WorkflowRig rig = WorkflowRig.of(expiringWithAGroup())) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened task = openedBy(rig.activities().nextProjection()).get(0);

      workflow.decide(
          complete(task, "h", answers(), List.of("socios/1/doc")));
      Projection done = rig.activities().nextProjection();

      assertEquals(List.of("partners/1/doc"),
          done.steps().data().get("h").uncheckedFields());
    }
  }

  @Test
  void theConfirmationOfTheLastRoundJoinsTheMarksOfTheRounds() {
    try (WorkflowRig rig = WorkflowRig.of(sequentialRepetition(),
        Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      IncidentOpened incident = stoppedAtTheSecondRound(rig, workflow);

      workflow.resolveIncident(resolution(incident, ResolutionInput.CONFIRM,
          Map.of("nota", "z", "cep", "w"), List.of("cep")));
      Projection last = rig.activities().nextProjection();

      assertEquals(List.of("observacao", "postal"),
          last.steps().data().get("h").uncheckedFields());
    }
  }

  @Test
  void theRetryOfAnIncidentMarksNothingOfItsOwn() {
    try (WorkflowRig rig = WorkflowRig.of(sequentialRepetition(),
        Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      IncidentOpened incident = stoppedAtTheSecondRound(rig, workflow);

      workflow.resolveIncident(resolution(incident, ResolutionInput.RETRY,
          Map.of(), List.of("cep")));
      StepOpened again = openedBy(rig.activities().nextProjection()).get(0);
      workflow.decide(complete(again, "h", Map.of("nota", "z", "cep", "w"),
          List.of()));
      Projection last = rig.activities().nextProjection();

      assertEquals(List.of("observacao"),
          last.steps().data().get("h").uncheckedFields());
    }
  }

  @Test
  void theSkipOfTheLastRoundKeepsTheMarksOfTheEarlierOnes() {
    try (WorkflowRig rig = WorkflowRig.of(sequentialRepetition(),
        Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      IncidentOpened incident = stoppedAtTheSecondRound(rig, workflow);

      workflow.resolveIncident(resolution(incident, ResolutionInput.SKIP,
          Map.of(), List.of("cep")));
      Projection skipped = rig.activities().nextProjection();

      assertEquals(List.of("observacao"),
          skipped.steps().data().get("h").uncheckedFields());
    }
  }
}
