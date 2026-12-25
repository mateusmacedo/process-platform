package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jboss.logmanager.ExtLogRecord;
import org.jboss.logmanager.Level;
import org.junit.jupiter.api.Test;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.process.graph.domain.model.Assignee;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.AssigneeView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentResolved;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentWithdrawn;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MilestoneReached;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MilestoneSettled;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepWithdrawn;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.failure.ApplicationFailure;

/**
 * Os incidentes no workflow (ADR 0043): a tarefa humana e a aprovação
 * vencidas com a política de abrir incidente ou de reatribuir, a espera por
 * vaga vencida, cada resolução de cada origem e as recusas do validador.
 */
class InterpreterWorkflowIncidentsTest {

  private static final String MILESTONE = "Em análise";
  private static final Duration PAST_THE_DUE_IN = Duration.ofHours(3);

  private static ResolutionInput resolution(String deliveryId,
      String incident, String activation, String kind) {
    return resolution(deliveryId, incident, activation, kind, null, Map.of());
  }

  private static ResolutionInput resolution(String deliveryId,
      String incident, String activation, String kind, String exit,
      Map<String, Object> values) {
    return new ResolutionInput(deliveryId, incident, activation, kind, exit,
        values, null, null, null);
  }

  private static String refusalOf(Runnable update) {
    WorkflowUpdateException refused = assertThrows(
        WorkflowUpdateException.class, update::run);
    return assertInstanceOf(ApplicationFailure.class, refused.getCause())
        .getType();
  }

  private static Node expiring(Node attended, String policy) {
    return attended.with(NodeField.DUE_IN, RunGraphs.hours(2))
        .with(NodeField.ON_EXPIRY, policy);
  }

  /** A tarefa humana "h", com a nota obrigatória, e depois a tarefa "after". */
  private static Graph humanFlow(String policy) {
    Node human = expiring(RunGraphs.withFields(node("h", NodeKind.HUMAN_TASK),
        RunGraphs.required("nota", "text")), policy)
        .with(NodeField.EXPIRY_ASSIGNEE, new Assignee("role", "r-backup"));
    return graph(List.of(node("s", NodeKind.START), human, task("after"),
        end("e")),
        List.of(link("s", "h"), link("h", "after"), link("after", "e")));
  }

  /** A aprovação "a": o aprovado segue para "yes"; o rejeitado, para "no". */
  private static Graph approvalFlow() {
    Node approval = expiring(RunGraphs.withFields(node("a",
        NodeKind.APPROVAL), RunGraphs.required("nota", "text")),
        "open-incident");
    return graph(
        List.of(node("s", NodeKind.START), approval, task("yes"), task("no"),
            end("e")),
        List.of(link("s", "a"), link("a", Ports.APPROVED, "yes"),
            link("a", Ports.REJECTED, "no"), link("yes", "e"),
            link("no", "e")));
  }

  /** A tarefa "ma", ligada ao marco, entre o Início e o Fim. */
  private static Graph milestoneFlow() {
    return graph(List.of(node("s", NodeKind.START),
        task("ma").with(NodeField.MILESTONE, MILESTONE), end("e")),
        List.of(link("s", "ma"), link("ma", "e")));
  }

  /**
   * O subprocesso "sp" com a tarefa humana que abre incidente, preso à
   * exceção interruptiva "x", e a tarefa "t" no outro ramo.
   */
  private static Graph interruptibleIncident(boolean endsOnException) {
    Graph inner = graph(
        List.of(node("is", NodeKind.START),
            expiring(node("h", NodeKind.HUMAN_TASK), "open-incident"),
            end("ie")),
        List.of(link("is", "h"), link("h", "ie")));
    return graph(
        List.of(node("s", NodeKind.START), RunGraphs.split("p", "a", "b"),
            task("t"), RunGraphs.subprocess("sp", inner),
            RunGraphs.exception("x", "sp"), task("after"), end("e1"),
            end("e2"), end("e3")),
        List.of(link("s", "p"), link("p", "a", "t"), link("p", "b", "sp"),
            link("t", "e1"), link("sp", "e2"),
            link("x", endsOnException ? "e3" : "after"),
            link("after", "e3")));
  }

  /** Dois ramos: a tarefa "t" e a tarefa "ma", ligada ao marco, até a junção. */
  private static Graph personBesideAMilestone() {
    Node marked = task("ma").with(NodeField.MILESTONE, MILESTONE);
    return graph(
        List.of(node("s", NodeKind.START), RunGraphs.split("p", "a", "b"),
            task("t"), marked, node("j", NodeKind.PARALLEL_JOIN), end("e")),
        List.of(link("s", "p"), link("p", "a", "t"), link("p", "b", "ma"),
            link("t", "j"), link("ma", "j"), link("j", "e")));
  }

  private static DecisionInput raiseOnTheSubprocess() {
    return new DecisionInput("e-raise", "r-1.sp", null, "sp",
        DecisionInput.RAISE, List.of(), Map.of(), null, "x");
  }

  private static StepOpened openedAt(String step, Projection projection) {
    for (EffectView effect : projection.effects()) {
      if (effect instanceof StepOpened opened && opened.step().equals(step)) {
        return opened;
      }
    }
    throw new AssertionError("a projeção não abre " + step);
  }

  private static IncidentOpened incidentOf(Projection projection) {
    return assertInstanceOf(IncidentOpened.class,
        projection.effects().get(projection.effects().size() - 1));
  }

  /**
   * NOTE: o histórico deste cenário é o {@code incidents} do
   * {@link RecordedHistoriesReplayTest}.
   */
  @Test
  void theExpiredTaskOpensAnIncidentAndTheRetryReopensItAsANewActivation() {
    try (WorkflowRig rig = WorkflowRig.of(humanFlow("open-incident"))) {
      RunWorkflow workflow = rig.start("r-incident", List.of());
      StepOpened h = assertInstanceOf(StepOpened.class,
          rig.activities().nextProjection().effects().get(0));

      rig.environment().sleep(PAST_THE_DUE_IN);
      Projection stopped = rig.activities().nextProjection();
      IncidentOpened incident = incidentOf(stopped);
      workflow.resolveIncident(resolution("evt-retry", incident.incident(),
          h.activation(), ResolutionInput.RETRY));
      Projection reopened = rig.activities().nextProjection();
      StepOpened again = assertInstanceOf(StepOpened.class,
          reopened.effects().get(1));
      workflow.decide(new DecisionInput("e-1", "r-incident." + again
          .activation(), again.activation(), "h", DecisionInput.COMPLETE,
          List.of(), Map.of("nota", "feito"), null, null));
      StepOpened after = assertInstanceOf(StepOpened.class,
          rig.activities().nextProjection().effects().get(1));
      workflow.decide(InterpreterWorkflowTest.complete("e-2",
          after.activation(), "after"));
      RunView done = rig.stub("r-incident").getResult(RunView.class);
      rig.recordHistory("r-incident", "incidents");

      assertEquals("r-incident/expired-" + h.activation(), stopped.cause());
      assertEquals(new StepWithdrawn(h.activation(), "h", "h",
          InterpreterWorkflow.EXPIRED), stopped.effects().get(0));
      assertEquals("incident-1", incident.incident());
      assertEquals(h.activation(), incident.activation());
      assertEquals("task-expired", incident.cause());
      assertNull(incident.milestone());
      assertEquals(h.form(), incident.form());
      assertEquals("evt-retry", reopened.cause());
      assertEquals(new IncidentResolved(h.activation(), "incident-1",
          ResolutionInput.RETRY), reopened.effects().get(0));
      assertNotEquals(h.activation(), again.activation());
      assertEquals(h.assignee(), again.assignee());
      assertEquals(RunView.COMPLETED, done.status());
      assertEquals(Map.of("campo_nota", "feito"), done.data().get("h"));
    }
  }

  @Test
  void theConfirmationConcludesTheStepWithTheValues() {
    try (WorkflowRig rig = WorkflowRig.of(humanFlow("open-incident"))) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened h = assertInstanceOf(StepOpened.class,
          rig.activities().nextProjection().effects().get(0));
      rig.environment().sleep(PAST_THE_DUE_IN);
      IncidentOpened incident = incidentOf(rig.activities().nextProjection());

      workflow.resolveIncident(resolution("evt-confirm",
          incident.incident(), h.activation(), ResolutionInput.CONFIRM, null,
          Map.of("nota", "confirmada")));
      Projection confirmed = rig.activities().nextProjection();

      assertEquals(new IncidentResolved(h.activation(), "incident-1",
          ResolutionInput.CONFIRM), confirmed.effects().get(0));
      assertEquals("after", assertInstanceOf(StepOpened.class,
          confirmed.effects().get(1)).step());
      assertEquals(Map.of("campo_nota", "confirmada"),
          workflow.view().data().get("h"));
    }
  }

  /** A tarefa "h" com o motivo, obrigatório, que só aparece no valor alto. */
  private static Graph conditionalFlow() {
    Node human = expiring(RunGraphs.withFields(node("h", NodeKind.HUMAN_TASK),
        RunGraphs.required("valor", "number"),
        RunGraphs.required("motivo", "text")
            .withVisibleWhen("formulario.campo_valor > 1000")),
        "open-incident");
    return graph(List.of(node("s", NodeKind.START), human, task("after"),
        end("e")),
        List.of(link("s", "h"), link("h", "after"), link("after", "e")));
  }

  @Test
  void theConfirmationDropsTheHiddenFieldAndAsksTheShownOne() {
    try (WorkflowRig rig = WorkflowRig.of(conditionalFlow())) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened h = assertInstanceOf(StepOpened.class,
          rig.activities().nextProjection().effects().get(0));
      rig.environment().sleep(PAST_THE_DUE_IN);
      IncidentOpened incident = incidentOf(rig.activities().nextProjection());

      String refused = refusalOf(() -> workflow.resolveIncident(resolution(
          "evt-high", incident.incident(), h.activation(),
          ResolutionInput.CONFIRM, null, Map.of("valor", 5000))));
      workflow.resolveIncident(resolution("evt-low", incident.incident(),
          h.activation(), ResolutionInput.CONFIRM, null,
          Map.of("valor", 10, "motivo", "não vale")));
      rig.activities().nextProjection();

      assertEquals(ResolutionInput.INVALID_RESOLUTION, refused);
      assertEquals(Set.of("campo_valor"),
          workflow.view().data().get("h").keySet());
      assertEquals(List.of("campo_valor", "campo_motivo"),
          h.form().fields().stream().map(EffectView.FieldView::key).toList());
    }
  }

  /** A tarefa "h" com o grupo de sócios, em que o nome é obrigatório. */
  private static Graph groupFlow() {
    StepField partners = RunGraphs.required("socios", StepField.GROUP)
        .withFields(List.of(RunGraphs.required("nome", StepField.TEXT),
            RunGraphs.field("cota", "number")));
    Node human = expiring(RunGraphs.withFields(node("h", NodeKind.HUMAN_TASK),
        partners), "open-incident");
    return graph(List.of(node("s", NodeKind.START), human, task("after"),
        end("e")),
        List.of(link("s", "h"), link("h", "after"), link("after", "e")));
  }

  @Test
  void theConfirmationTakesTheRowsOfAGroupAndRefusesABadOne() {
    try (WorkflowRig rig = WorkflowRig.of(groupFlow())) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened h = assertInstanceOf(StepOpened.class,
          rig.activities().nextProjection().effects().get(0));
      rig.environment().sleep(PAST_THE_DUE_IN);
      IncidentOpened incident = incidentOf(rig.activities().nextProjection());

      String refused = refusalOf(() -> workflow.resolveIncident(resolution(
          "evt-nameless", incident.incident(), h.activation(),
          ResolutionInput.CONFIRM, null,
          Map.of("socios", List.of(Map.of("cota", 40))))));
      workflow.resolveIncident(resolution("evt-rows", incident.incident(),
          h.activation(), ResolutionInput.CONFIRM, null,
          Map.of("socios", List.of(Map.of("nome", "Ana", "cota", 60),
              Map.of("nome", "Bia")))));
      rig.activities().nextProjection();

      assertEquals(ResolutionInput.INVALID_RESOLUTION, refused);
      assertEquals(Map.of("campo_socios",
          List.of(Map.of("campo_nome", "Ana", "campo_cota", 60.0),
              Map.of("campo_nome", "Bia"))),
          workflow.view().data().get("h"));
    }
  }

  @Test
  void theSkipFollowsWithoutTheRequiredValues() {
    try (WorkflowRig rig = WorkflowRig.of(humanFlow("open-incident"))) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened h = assertInstanceOf(StepOpened.class,
          rig.activities().nextProjection().effects().get(0));
      rig.environment().sleep(PAST_THE_DUE_IN);
      IncidentOpened incident = incidentOf(rig.activities().nextProjection());

      String refused = refusalOf(() -> workflow.resolveIncident(resolution(
          "evt-empty", incident.incident(), h.activation(),
          ResolutionInput.CONFIRM)));
      workflow.resolveIncident(resolution("evt-skip", incident.incident(),
          h.activation(), ResolutionInput.SKIP));
      Projection skipped = rig.activities().nextProjection();

      assertEquals(ResolutionInput.INVALID_RESOLUTION, refused);
      assertEquals("after", assertInstanceOf(StepOpened.class,
          skipped.effects().get(1)).step());
      assertEquals(Map.of(), workflow.view().data().get("h"));
    }
  }

  @Test
  void theReassignmentReopensTheTaskWithTheChosenAssignee() {
    try (WorkflowRig rig = WorkflowRig.of(humanFlow("open-incident"))) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened h = assertInstanceOf(StepOpened.class,
          rig.activities().nextProjection().effects().get(0));
      rig.environment().sleep(PAST_THE_DUE_IN);
      IncidentOpened incident = incidentOf(rig.activities().nextProjection());

      workflow.resolveIncident(new ResolutionInput("evt-reassign",
          incident.incident(), h.activation(), ResolutionInput.REASSIGN,
          null, Map.of(), "person", "p-bia", "trocar"));
      Projection reopened = rig.activities().nextProjection();
      StepOpened again = assertInstanceOf(StepOpened.class,
          reopened.effects().get(1));
      rig.environment().sleep(PAST_THE_DUE_IN);
      IncidentOpened second = incidentOf(rig.activities().nextProjection());
      workflow.resolveIncident(new ResolutionInput("evt-anyone",
          second.incident(), again.activation(), ResolutionInput.REASSIGN,
          null, Map.of(), null, null, null));
      StepOpened anyone = assertInstanceOf(StepOpened.class,
          rig.activities().nextProjection().effects().get(1));

      assertEquals(new AssigneeView("person", "p-bia"), again.assignee());
      assertEquals("incident-2", second.incident());
      assertNull(anyone.assignee());
    }
  }

  @Test
  void theReassignmentPolicyReopensTheExpiredTaskWithoutAnIncident() {
    try (WorkflowRig rig = WorkflowRig.of(humanFlow("reassign"))) {
      rig.start("r-1", List.of());
      StepOpened h = assertInstanceOf(StepOpened.class,
          rig.activities().nextProjection().effects().get(0));

      rig.environment().sleep(PAST_THE_DUE_IN);
      Projection reassigned = rig.activities().nextProjection();

      assertEquals("r-1/expired-" + h.activation(), reassigned.cause());
      assertEquals(new StepWithdrawn(h.activation(), "h", "h",
          InterpreterWorkflow.EXPIRED), reassigned.effects().get(0));
      StepOpened again = assertInstanceOf(StepOpened.class,
          reassigned.effects().get(1));
      assertNotEquals(h.activation(), again.activation());
      assertEquals(new AssigneeView("role", "r-backup"), again.assignee());
      Duration between = Duration.between(Instant.parse(h.dueAt()),
          Instant.parse(again.dueAt()));
      long driftMinutes = Math
          .abs(between.toMinutes() - Duration.ofHours(2).toMinutes());
      assertTrue(driftMinutes <= 1,
          () -> "o prazo novo fica a " + between + " do anterior");
      assertEquals(2, reassigned.effects().size());
    }
  }

  @Test
  void theApprovalSkipsAndConfirmsByTheChosenExit() {
    try (WorkflowRig rig = WorkflowRig.of(approvalFlow())) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened a = assertInstanceOf(StepOpened.class,
          rig.activities().nextProjection().effects().get(0));
      rig.environment().sleep(PAST_THE_DUE_IN);
      IncidentOpened incident = incidentOf(rig.activities().nextProjection());

      String noExit = refusalOf(() -> workflow.resolveIncident(resolution(
          "evt-no-exit", incident.incident(), a.activation(),
          ResolutionInput.SKIP)));
      String noNote = refusalOf(() -> workflow.resolveIncident(resolution(
          "evt-no-note", incident.incident(), a.activation(),
          ResolutionInput.CONFIRM, Ports.APPROVED, Map.of())));
      workflow.resolveIncident(resolution("evt-skip", incident.incident(),
          a.activation(), ResolutionInput.SKIP, Ports.REJECTED, Map.of()));
      Projection skipped = rig.activities().nextProjection();

      assertEquals(ResolutionInput.INVALID_RESOLUTION, noExit);
      assertEquals(ResolutionInput.INVALID_RESOLUTION, noNote);
      assertEquals(List.of("approved", "rejected"), incident.form().choices()
          .stream().map(EffectView.OptionView::id).toList());
      assertEquals("no", assertInstanceOf(StepOpened.class,
          skipped.effects().get(1)).step());
    }
  }

  @Test
  void theApprovalConfirmsWithTheValuesAndTheExit() {
    try (WorkflowRig rig = WorkflowRig.of(approvalFlow())) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened a = assertInstanceOf(StepOpened.class,
          rig.activities().nextProjection().effects().get(0));
      rig.environment().sleep(PAST_THE_DUE_IN);
      IncidentOpened incident = incidentOf(rig.activities().nextProjection());

      workflow.resolveIncident(resolution("evt-confirm", incident.incident(),
          a.activation(), ResolutionInput.CONFIRM, Ports.APPROVED,
          Map.of("nota", "ok")));
      Projection confirmed = rig.activities().nextProjection();

      assertEquals("yes", assertInstanceOf(StepOpened.class,
          confirmed.effects().get(1)).step());
    }
  }

  @Test
  void theValidatorRefusesWhatTheIncidentDoesNotTake() {
    try (WorkflowRig rig = WorkflowRig.of(humanFlow("open-incident"))) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened h = assertInstanceOf(StepOpened.class,
          rig.activities().nextProjection().effects().get(0));

      String early = refusalOf(() -> workflow.resolveIncident(resolution(
          "evt-early", "incident-1", h.activation(), ResolutionInput.RETRY)));
      rig.environment().sleep(PAST_THE_DUE_IN);
      IncidentOpened incident = incidentOf(rig.activities().nextProjection());
      workflow.pause();
      rig.activities().nextResult();
      String paused = refusalOf(() -> workflow.resolveIncident(resolution(
          "evt-paused", incident.incident(), h.activation(),
          ResolutionInput.RETRY)));
      workflow.resume();
      rig.activities().nextResult();
      String unknown = refusalOf(() -> workflow.resolveIncident(resolution(
          "evt-unknown", incident.incident(), h.activation(), "other")));
      workflow.resolveIncident(resolution("evt-retry", incident.incident(),
          h.activation(), ResolutionInput.RETRY));
      rig.activities().nextProjection();
      String again = refusalOf(() -> workflow.resolveIncident(resolution(
          "evt-again", incident.incident(), h.activation(),
          ResolutionInput.SKIP)));

      assertEquals(ResolutionInput.INCIDENT_RESOLVED, early);
      assertEquals(ResolutionInput.RUN_PAUSED, paused);
      assertEquals(ResolutionInput.INVALID_RESOLUTION, unknown);
      assertEquals(ResolutionInput.INCIDENT_RESOLVED, again);
    }
  }

  @Test
  void theExpiredCapacityWaitOpensAnIncidentAndTheSkipFollowsWithoutTheMilestone() {
    try (WorkflowRig rig = WorkflowRig.of(milestoneFlow())) {
      RunWorkflow workflow = rig.start("r-1", List.of(MILESTONE));
      MilestoneReached reached = assertInstanceOf(MilestoneReached.class,
          rig.activities().nextProjection().effects().get(0));

      workflow.capacityWaitExpired(new CapacityExpiryInput("evt-expired",
          MILESTONE, "col-1"));
      workflow.capacityWaitExpired(new CapacityExpiryInput("evt-expired",
          MILESTONE, "col-1"));
      Projection stopped = rig.activities().nextProjection();
      IncidentOpened incident = incidentOf(stopped);
      workflow.capacityWaitExpired(new CapacityExpiryInput("evt-again",
          MILESTONE, "col-1"));
      String confirm = refusalOf(() -> workflow.resolveIncident(resolution(
          "evt-confirm", incident.incident(), reached.activation(),
          ResolutionInput.CONFIRM)));
      workflow.resolveIncident(resolution("evt-skip", incident.incident(),
          reached.activation(), ResolutionInput.SKIP));
      Projection skipped = rig.activities().nextProjection();

      assertEquals("evt-expired", stopped.cause());
      assertEquals(new IncidentOpened(reached.activation(), "incident-1",
          "ma", "ma", "capacity-expired", MILESTONE, null, null), incident);
      assertEquals(1, stopped.effects().size());
      assertEquals(ResolutionInput.INVALID_RESOLUTION, confirm);
      assertEquals(new IncidentResolved(reached.activation(), "incident-1",
          ResolutionInput.SKIP), skipped.effects().get(0));
      assertEquals("ma", assertInstanceOf(StepOpened.class,
          skipped.effects().get(1)).step());
    }
  }

  @Test
  void theExpiredTaskLeavesAWarningThatLeadsToTheIncident() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.of(humanFlow("open-incident"))) {
      rig.start("r-1", List.of());
      StepOpened h = assertInstanceOf(StepOpened.class,
          rig.activities().nextProjection().effects().get(0));

      rig.environment().sleep(PAST_THE_DUE_IN);
      rig.activities().nextProjection();

      String start = "Tarefa vencida; a etapa para num incidente";
      assertEquals(
          List.of(start + " run=r-1 ativação=" + h.activation()
              + " origem=task-expired operação=" + WorkflowRig.CORRELATION),
          log.messagesStartingWith(start));
      assertLeadsToTheIncident(log.lineStartingWith(start), h.activation());
    }
  }

  private static void assertLeadsToTheIncident(ExtLogRecord line,
      String activation) {
    assertEquals(Level.WARN, line.getLevel());
    assertEquals("incident-1", line.getMdc(LogContext.INCIDENT_ID));
    assertEquals(activation, line.getMdc(LogContext.ACTIVATION_ID));
    assertEquals("r-1", line.getMdc(LogContext.RUN_ID));
    assertEquals(WorkflowRig.CORRELATION,
        line.getMdc(LogContext.OPERATION_ID));
  }

  @Test
  void theExpiredCapacityWaitLeavesAWarningAndItsRepetitionALineAndAMeasure() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        CapturedMeasures measures = new CapturedMeasures();
        WorkflowRig rig = WorkflowRig.of(milestoneFlow())) {
      RunWorkflow workflow = rig.start("r-1", List.of(MILESTONE));
      MilestoneReached reached = assertInstanceOf(MilestoneReached.class,
          rig.activities().nextProjection().effects().get(0));

      workflow.capacityWaitExpired(new CapacityExpiryInput("evt-expired",
          MILESTONE, "col-1"));
      workflow.capacityWaitExpired(new CapacityExpiryInput("evt-expired",
          MILESTONE, "col-1"));
      rig.activities().nextProjection();
      workflow.resolveIncident(resolution("evt-skip", "incident-1",
          reached.activation(), ResolutionInput.SKIP));

      String start = "Vaga vencida; o marco para num incidente";
      assertEquals(List.of(start + " run=r-1 ativação=" + reached.activation()
          + " origem=capacity-expired marco=" + MILESTONE + " operação="
          + WorkflowRig.CORRELATION), log.messagesStartingWith(start));
      assertLeadsToTheIncident(log.lineStartingWith(start),
          reached.activation());
      assertEquals(
          List.of("Vencimento de vaga descartado; nada muda run=r-1 marco="
              + MILESTONE + " evento=evt-expired motivo=repeated operação="
              + WorkflowRig.CORRELATION),
          log.messagesStartingWith("Vencimento de vaga descartado"));
      assertEquals(List.of(WorkflowMeasures.REPEATED),
          measures.reasonsOf(MetricLines.CAPACITY_EXPIRY_DISCARDED));
    }
  }

  @Test
  void theRepeatedAnswerOfAMilestoneLeavesALineAndAMeasure() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        CapturedMeasures measures = new CapturedMeasures();
        WorkflowRig rig = WorkflowRig.of(milestoneFlow())) {
      RunWorkflow workflow = rig.start("r-1", List.of(MILESTONE));
      rig.activities().nextProjection();
      MilestoneAnswer applied = new MilestoneAnswer("evt-applied", MILESTONE,
          "applied", "col-1", null);

      workflow.milestoneAnswered(applied);
      workflow.milestoneAnswered(applied);
      StepOpened opened = openedAt("ma", rig.activities().nextProjection());
      workflow.decide(InterpreterWorkflowTest.complete("e-1",
          opened.activation(), "ma"));

      assertEquals(
          List.of("Resposta de marco descartada; nada muda run=r-1 marco="
              + MILESTONE + " evento=evt-applied motivo=repeated operação="
              + WorkflowRig.CORRELATION),
          log.messagesStartingWith("Resposta de marco"));
      assertEquals(List.of(WorkflowMeasures.REPEATED),
          measures.reasonsOf(MetricLines.MILESTONE_ANSWER_DISCARDED));
      assertEquals(MILESTONE,
          measures.linesOf(MetricLines.MILESTONE_ANSWER_DISCARDED).getFirst()
              .path("milestone").asText());
    }
  }

  @Test
  void theRetryOfTheCapacityWaitAsksTheMilestoneAgain() {
    try (WorkflowRig rig = WorkflowRig.of(personBesideAMilestone())) {
      RunWorkflow workflow = rig.start("r-1", List.of(MILESTONE));
      Projection first = rig.activities().nextProjection();
      MilestoneReached reached = first.effects().stream()
          .filter(MilestoneReached.class::isInstance)
          .map(MilestoneReached.class::cast).findFirst().orElseThrow();
      StepOpened t = openedAt("t", first);
      workflow.capacityWaitExpired(new CapacityExpiryInput("evt-expired",
          MILESTONE, "col-1"));
      IncidentOpened incident = incidentOf(rig.activities().nextProjection());
      workflow.decide(InterpreterWorkflowTest.complete("e-t", t.activation(),
          "t"));
      rig.activities().nextProjection();

      workflow.resolveIncident(resolution("evt-retry", incident.incident(),
          reached.activation(), ResolutionInput.RETRY));
      Projection retried = rig.activities().nextProjection();
      MilestoneReached again = assertInstanceOf(MilestoneReached.class,
          retried.effects().get(1));
      workflow.milestoneAnswered(new MilestoneAnswer("evt-applied",
          MILESTONE, "applied", "col-1", null));
      Projection settled = rig.activities().nextProjection();

      assertEquals("evt-retry", retried.cause());
      assertEquals(new IncidentResolved(reached.activation(), "incident-1",
          ResolutionInput.RETRY), retried.effects().get(0));
      assertEquals(new MilestoneReached("milestone-2", "ma", "ma", MILESTONE),
          again);
      assertEquals("milestone-2", assertInstanceOf(MilestoneSettled.class,
          settled.effects().get(0)).activation());
      assertEquals("ma", assertInstanceOf(StepOpened.class,
          settled.effects().get(1)).step());
    }
  }

  @Test
  void thePauseReachesTheSafePointWhenTheOnlyMilestoneIsInAnIncident() {
    try (WorkflowRig rig = WorkflowRig.of(milestoneFlow())) {
      RunWorkflow workflow = rig.start("r-1", List.of(MILESTONE));
      rig.activities().nextProjection();
      workflow.pause();

      workflow.capacityWaitExpired(new CapacityExpiryInput("evt-expired",
          MILESTONE, "col-1"));
      rig.activities().nextProjection();
      EngineResult paused = rig.activities().nextResult();

      assertEquals(EngineResult.PAUSED, paused.state());
    }
  }

  @Test
  void anExpiryWithoutAMilestoneWaitingChangesNothing() {
    try (WorkflowRig rig = WorkflowRig.of(milestoneFlow())) {
      RunWorkflow workflow = rig.start("r-1", List.of(MILESTONE));
      rig.activities().nextProjection();

      workflow.capacityWaitExpired(new CapacityExpiryInput("evt-other",
          "Outro marco", "col-9"));
      workflow.milestoneAnswered(new MilestoneAnswer("evt-applied",
          MILESTONE, "applied", "col-1", null));
      Projection settled = rig.activities().nextProjection();

      assertEquals("evt-applied", settled.cause());
    }
  }

  @Test
  void theIncidentOfAStepThatAnExceptionInterruptsIsWithdrawn() {
    try (WorkflowRig rig = WorkflowRig.of(interruptibleIncident(false))) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      Projection first = rig.activities().nextProjection();
      StepOpened h = openedAt("sp/h", first);
      StepOpened t = openedAt("t", first);
      rig.environment().sleep(PAST_THE_DUE_IN);
      IncidentOpened incident = incidentOf(rig.activities().nextProjection());
      rig.activities().holdProjections();
      workflow.decide(InterpreterWorkflowTest.complete("e-t", t.activation(),
          "t"));
      rig.activities().awaitProjectionHeld();

      workflow.decide(raiseOnTheSubprocess());
      workflow.resolveIncident(resolution("evt-late", incident.incident(),
          h.activation(), ResolutionInput.RETRY));
      String twice = refusalOf(() -> workflow.resolveIncident(resolution(
          "evt-twice", incident.incident(), h.activation(),
          ResolutionInput.SKIP)));
      rig.activities().releaseProjections();
      rig.activities().nextProjection();
      Projection raised = rig.activities().nextProjection();
      ResolutionRejection rejected = rig.activities()
          .nextResolutionRejection();

      assertEquals(ResolutionInput.INCIDENT_RESOLVED, twice);
      assertEquals(new IncidentWithdrawn(h.activation(), "incident-1",
          InterpreterWorkflow.INTERRUPTED),
          raised.effects().stream()
              .filter(IncidentWithdrawn.class::isInstance).findFirst()
              .orElseThrow());
      assertEquals(new ResolutionRejection(WorkflowRig.WORKSPACE, "r-1",
          "incident-1", ResolutionInput.INCIDENT_RESOLVED, null, "evt-late",
          WorkflowRig.CORRELATION), rejected);
    }
  }

  @Test
  void aResolutionOnItsWayWhenTheRunEndsIsRejectedAsClosed() {
    try (WorkflowRig rig = WorkflowRig.of(interruptibleIncident(true))) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      Projection first = rig.activities().nextProjection();
      StepOpened h = openedAt("sp/h", first);
      StepOpened t = openedAt("t", first);
      rig.environment().sleep(PAST_THE_DUE_IN);
      IncidentOpened incident = incidentOf(rig.activities().nextProjection());
      rig.activities().holdProjections();
      workflow.decide(InterpreterWorkflowTest.complete("e-t", t.activation(),
          "t"));
      rig.activities().awaitProjectionHeld();

      workflow.decide(raiseOnTheSubprocess());
      workflow.resolveIncident(resolution("evt-late", incident.incident(),
          h.activation(), ResolutionInput.RETRY));
      rig.activities().releaseProjections();
      RunView done = rig.stub("r-1").getResult(RunView.class);
      ResolutionRejection rejected = rig.activities()
          .nextResolutionRejection();

      assertEquals(RunView.COMPLETED, done.status());
      assertEquals(ResolutionInput.RUN_CLOSED, rejected.reason());
      assertEquals("evt-late", rejected.cause());
    }
  }

  @Test
  void aResolutionBeforeTheRunStartsIsRefused() {
    try (WorkflowRig rig = WorkflowRig.of(humanFlow("open-incident"))) {
      rig.activities().holdLoads();
      RunWorkflow workflow = rig.start("r-1", List.of());

      String early = refusalOf(() -> workflow.resolveIncident(resolution(
          "evt-early", "incident-1", "token-1", ResolutionInput.RETRY)));
      rig.activities().releaseLoads();

      assertEquals(ResolutionInput.INCIDENT_RESOLVED, early);
    }
  }

  @Test
  void theReassignmentPolicyWithoutAValidAssigneeKeepsTheOneOfTheStep() {
    Node human = expiring(node("h", NodeKind.HUMAN_TASK), "reassign")
        .with(NodeField.ASSIGNEE, new Assignee("person", "p-dono"));
    try (WorkflowRig rig = WorkflowRig.of(graph(
        List.of(node("s", NodeKind.START), human, end("e")),
        List.of(link("s", "h"), link("h", "e"))))) {
      rig.start("r-1", List.of());
      rig.activities().nextProjection();

      rig.environment().sleep(PAST_THE_DUE_IN);
      StepOpened again = assertInstanceOf(StepOpened.class,
          rig.activities().nextProjection().effects().get(1));

      assertEquals(new AssigneeView("person", "p-dono"), again.assignee());
    }
  }
}
