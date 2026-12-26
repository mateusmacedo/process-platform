package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.hours;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Assignee;
import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.StepCandidate;
import dev.processplatform.process.graph.domain.model.StepCandidates;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.AssigneeView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;

/**
 * A quem a tarefa humana é oferecida no workflow: os candidatos do desenho,
 * só nas versões da semântica 4 em diante, ou ninguém.
 */
class InterpreterWorkflowCandidatesTest {

  private static final String RUN = "r-1";
  private static final String CARD_OWNER = "p-ana";
  private static final String UNASSIGNED = "Tarefa sem candidato";
  private static final Candidate CARD = new Candidate("card-assignee", null);
  private static final Candidate LEGAL = new Candidate("group", "g-legal");
  private static final AssigneeView TO_LEGAL = new AssigneeView("group",
      "g-legal");

  private static Node human(Candidate... candidates) {
    return node("h", NodeKind.HUMAN_TASK).with(NodeField.CANDIDATES,
        List.of(candidates));
  }

  private static StepOpened openedBy(Projection projection) {
    return projection.effects().stream().filter(StepOpened.class::isInstance)
        .map(StepOpened.class::cast).findFirst().orElseThrow();
  }

  private static StepOpened openedIn(WorkflowRig rig, String cardAssignee) {
    rig.start(RUN, List.of(), cardAssignee);
    return openedBy(rig.activities().nextProjection());
  }

  /** Vence em duas horas, e a política reabre a tarefa. */
  private static Node expiring(Node attended) {
    return attended.with(NodeField.DUE_IN, hours(2))
        .with(NodeField.ON_EXPIRY, "reassign");
  }

  private static Node expiringToTheCard(Node attended) {
    return expiring(attended).with(NodeField.EXPIRY_ASSIGNEE,
        new Assignee(CARD.kind(), null));
  }

  /** A tarefa que venceu e reabriu, num cartão sem responsável. */
  private static StepOpened reopenedIn(WorkflowRig rig) {
    openedIn(rig, null);
    rig.environment().sleep(Duration.ofHours(3));
    return openedBy(rig.activities().nextProjection());
  }

  private static StepOpened resumedIn(WorkflowRig rig,
      StepCandidates candidates) {
    ResumeEntry entry = new ResumeEntry("h", "token-1", 2, List.of(),
        Map.of(), Map.of(), null, null, null, Map.of(), List.of(), candidates);
    RunWorkflow workflow = rig.client().newWorkflowStub(RunWorkflow.class,
        WorkflowOptions.newBuilder().setWorkflowId(RUN)
            .setTaskQueue(WorkflowRig.QUEUE).build());
    WorkflowClient.start(workflow::run, new RunInput(WorkflowRig.WORKSPACE,
        RUN, "p-buy", 2, List.of(), WorkflowRig.CAUSE,
        WorkflowRig.CORRELATION, CARD_OWNER, null, null, entry));
    return openedBy(rig.activities().nextProjection());
  }

  @Test
  void theTaskOpensToTheUnionOfTheCandidates() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.of(around(human(CARD, LEGAL)),
            Semantics.CURRENT)) {
      StepOpened opened = openedIn(rig, CARD_OWNER);

      assertEquals(
          List.of(new AssigneeView("person", CARD_OWNER), TO_LEGAL),
          opened.candidates());
      assertNull(opened.assignee());
      assertEquals(List.of(), log.messagesStartingWith(UNASSIGNED));
    }
  }

  @Test
  void theTaskOfACardWithoutAnAssigneeOpensToNobodyWithAWarning() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.of(around(human(CARD)),
            Semantics.CURRENT)) {
      assertEquals(List.of(), openedIn(rig, null).candidates());

      assertEquals(
          List.of("Tarefa sem candidato run=r-1 ativação=token-1 etapa=h"
              + " motivo=card_without_assignee"),
          log.messagesStartingWith(UNASSIGNED));
    }
  }

  @Test
  void theTaskWithSomethingToReadKeepsItsCandidates() {
    Node briefed = human(LEGAL).with(NodeField.INSTRUCTIONS,
        "Confira o item");

    try (WorkflowRig rig = WorkflowRig.of(around(briefed),
        Semantics.CURRENT)) {
      StepOpened opened = openedIn(rig, null);

      assertNotNull(opened.form().brief());
      assertEquals(List.of(TO_LEGAL), opened.candidates());
    }
  }

  @Test
  void theVersionOfAnEarlierSemanticsOpensToItsAssignee() {
    Node both = human(LEGAL).with(NodeField.ASSIGNEE,
        new Assignee("role", "r-1"));

    try (WorkflowRig rig = WorkflowRig.of(around(both), new Semantics(3))) {
      StepOpened opened = openedIn(rig, null);

      assertNull(opened.candidates());
      assertEquals(new AssigneeView("role", "r-1"), opened.assignee());
    }
  }

  @Test
  void theReassignmentPolicyWithoutAValidAssigneeKeepsTheCandidates() {
    try (WorkflowRig rig = WorkflowRig.of(around(expiring(human(LEGAL))),
        Semantics.CURRENT)) {
      assertEquals(List.of(TO_LEGAL), reopenedIn(rig).candidates());
    }
  }

  @Test
  void theReassignmentToACardWithoutAnAssigneeKeepsTheCandidates() {
    Node step = expiringToTheCard(human(LEGAL));

    try (WorkflowRig rig = WorkflowRig.of(around(step), Semantics.CURRENT)) {
      StepOpened again = reopenedIn(rig);

      assertEquals(List.of(TO_LEGAL), again.candidates());
      assertNull(again.assignee());
    }
  }

  @Test
  void theReassignmentToACardWithoutAnAssigneeKeepsTheTaskOfNobody() {
    Node step = expiringToTheCard(human(CARD));

    try (WorkflowRig rig = WorkflowRig.of(around(step), Semantics.CURRENT)) {
      assertEquals(List.of(), reopenedIn(rig).candidates());
    }
  }

  @Test
  void theStepWithoutCandidatesStillReopensToAnyMemberInThatCard() {
    Node step = expiringToTheCard(node("h", NodeKind.HUMAN_TASK));

    try (WorkflowRig rig = WorkflowRig.of(around(step), Semantics.CURRENT)) {
      StepOpened again = reopenedIn(rig);

      assertNull(again.candidates());
      assertNull(again.assignee());
    }
  }

  @Test
  void theReassignmentPolicyGivesTheTaskToItsAssigneeAlone() {
    Node step = expiring(human(LEGAL)).with(NodeField.EXPIRY_ASSIGNEE,
        new Assignee("role", "r-backup"));

    try (WorkflowRig rig = WorkflowRig.of(around(step), Semantics.CURRENT)) {
      StepOpened again = reopenedIn(rig);

      assertNull(again.candidates());
      assertEquals(new AssigneeView("role", "r-backup"), again.assignee());
    }
  }

  @Test
  void theMigratedTaskKeepsTheCandidatesItHadAndNotTheOnesOfTheDrawing() {
    StepCandidates unit = new StepCandidates(
        List.of(new StepCandidate(StepCandidate.Kind.UNIT, "u-1")));

    try (WorkflowRig rig = WorkflowRig.of(around(human(LEGAL)),
        Semantics.CURRENT)) {
      assertEquals(List.of(new AssigneeView("unit", "u-1")),
          resumedIn(rig, unit).candidates());
    }
  }

  @Test
  void theMigratedTaskOfNobodyIsStillOfNobody() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.of(around(human(LEGAL)),
            Semantics.CURRENT)) {
      assertEquals(List.of(),
          resumedIn(rig, new StepCandidates(List.of())).candidates());

      assertEquals(
          List.of("Tarefa sem candidato run=r-1 ativação=token-1 etapa=h"
              + " motivo=no_candidate"),
          log.messagesStartingWith(UNASSIGNED));
    }
  }

  @Test
  void theMigratedTaskWithoutCandidatesStaysWithoutThem() {
    try (WorkflowRig rig = WorkflowRig.of(around(human(LEGAL)),
        Semantics.CURRENT)) {
      assertNull(resumedIn(rig, null).candidates());
    }
  }
}
