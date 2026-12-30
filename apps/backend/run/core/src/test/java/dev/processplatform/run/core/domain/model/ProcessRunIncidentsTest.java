package dev.processplatform.run.core.domain.model;

import java.util.HashMap;
import static dev.processplatform.run.core.RunSamples.NOW;
import static dev.processplatform.run.core.RunSamples.TOKEN_1;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.approvalForm;
import static dev.processplatform.run.core.RunSamples.assertRefused;
import static dev.processplatform.run.core.RunSamples.byAna;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static dev.processplatform.run.core.RunSamples.simpleForm;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.process.graph.domain.model.GroupSize;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.EngineState.Closed;
import dev.processplatform.run.core.domain.model.EngineState.Paused;
import dev.processplatform.run.core.domain.model.InterpreterEffect.IncidentOpened;
import dev.processplatform.run.core.domain.model.InterpreterEffect.IncidentResolved;
import dev.processplatform.run.core.domain.model.InterpreterEffect.IncidentWithdrawn;
import dev.processplatform.run.core.domain.model.InterpreterEffect.MilestoneReached;
import dev.processplatform.run.core.domain.model.InterpreterEffect.StepOpened;
import dev.processplatform.run.core.domain.model.InterpreterEffect.StepWithdrawn;

class ProcessRunIncidentsTest {

  private static final IncidentId INCIDENT = new IncidentId("incident-1");
  private static final ActivationId MILESTONE = new ActivationId(
      "milestone-1");
  private static final String MILESTONE_KEY = "approved";
  private static final ActivationId OF_THE_CLOCK = new ActivationId(
      "boundary-incident-1");
  private static final Incident.Detail STOPPED = new Incident.Detail(
      Optional.empty(), "A repetição parou.");

  /** A aprovação vencida com a política de abrir incidente. */
  private static ProcessRun withApprovalIncident() {
    return activeRun()
        .project(new StepOpened(TOKEN_1, "n-ok", "Aprovar", approvalForm(),
            Optional.empty(), Optional.of(NOW)), bySystem("evt-open"))
        .state()
        .project(new StepWithdrawn(TOKEN_1, "n-ok", "Aprovar",
            StepWithdrawn.Reason.EXPIRED), bySystem("r-1/expired-token-1"))
        .state()
        .project(new IncidentOpened(INCIDENT, TOKEN_1, "n-ok", "Aprovar",
            Incident.Cause.TASK_EXPIRED, Optional.empty(),
            Optional.of(approvalForm())), bySystem("r-1/expired-token-1"))
        .state();
  }

  /** O marco cuja espera por vaga venceu. */
  private static ProcessRun withCapacityIncident() {
    return activeRun()
        .project(new MilestoneReached(MILESTONE, "n-ok", "Aprovar",
            MILESTONE_KEY), bySystem("evt-step"))
        .state()
        .project(new IncidentOpened(INCIDENT, MILESTONE, "n-ok", "Aprovar",
            Incident.Cause.CAPACITY_EXPIRED, Optional.of(MILESTONE_KEY),
            Optional.empty()), bySystem("evt-expired"))
        .state();
  }

  private static ResolutionRequest request(ResolutionKind kind,
      Optional<String> exit) {
    return new ResolutionRequest(kind, exit, Map.of(), Optional.empty(),
        Optional.empty());
  }

  @Test
  void theExpiredTaskStopsInAnIncidentInTheSameActivation() {
    Change<ProcessRun> opened = activeRun()
        .project(new StepOpened(TOKEN_1, "n-ok", "Aprovar", simpleForm(),
            Optional.empty(), Optional.empty()), bySystem("evt-open"))
        .state()
        .project(new IncidentOpened(INCIDENT, TOKEN_1, "n-ok", "Aprovar",
            Incident.Cause.TASK_EXPIRED, Optional.empty(),
            Optional.of(simpleForm())), bySystem("evt-expired"));

    ProcessRun run = opened.state();
    assertEquals(List.of(new Activation(TOKEN_1, "n-ok", "Aprovar",
        Activation.Waiting.INCIDENT, Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.empty(), Optional.empty(),
        Optional.of(INCIDENT))), run.activations());
    Incident incident = run.incident(INCIDENT).orElseThrow();
    assertEquals(Incident.State.OPEN, incident.state());
    assertEquals(NOW, incident.openedAt());
    assertEquals(List.of(ResolutionKind.RETRY, ResolutionKind.SKIP,
        ResolutionKind.CONFIRM, ResolutionKind.REASSIGN),
        incident.allowedResolutions());
    assertEquals(List.of(new RunFact.IncidentOpened(
        occurrence("system", "evt-expired"), "incident-1", "token-1", "n-ok",
        "Aprovar", "task-expired", Optional.empty())), opened.facts());
    assertEquals("run.incident-opened.v1", opened.facts().get(0).type());
  }

  @Test
  void theCapacityIncidentKeepsTheMilestoneAndAcceptsOnlyRetryAndSkip() {
    ProcessRun run = withCapacityIncident();

    Incident incident = run.incident(INCIDENT).orElseThrow();
    assertEquals(Optional.of(MILESTONE_KEY), incident.milestone());
    assertEquals(List.of(ResolutionKind.RETRY, ResolutionKind.SKIP),
        incident.allowedResolutions());
    assertEquals(Activation.Waiting.INCIDENT,
        run.activation(MILESTONE).orElseThrow().waiting());
    assertEquals(false, run.awaitsMilestone(MILESTONE_KEY));
    assertEquals(List.of(ResolutionKind.RETRY, ResolutionKind.SKIP,
        ResolutionKind.CONFIRM), Incident.Cause.CHILD_FAILED.allowed());
  }

  /** A tarefa aberta e o incidente do relógio de uma borda dela. */
  private static Change<ProcessRun> withClockIncident(Incident.Cause cause) {
    return activeRun()
        .project(new StepOpened(TOKEN_1, "n-ok", "Aprovar", approvalForm(),
            Optional.empty(), Optional.empty()), bySystem("evt-open"))
        .state()
        .project(new IncidentOpened(INCIDENT, OF_THE_CLOCK, "n-ok", "Aprovar",
            cause, Optional.empty(), Optional.empty(), Optional.of(STOPPED)),
            bySystem("evt-clock"));
  }

  @Test
  void theIncidentOfTheClockKeepsTheTaskOpenAndSaysWhatStopped() {
    Change<ProcessRun> opened = withClockIncident(
        Incident.Cause.TIMER_NOT_EVALUATED);

    ProcessRun run = opened.state();
    assertEquals(List.of(TOKEN_1, OF_THE_CLOCK),
        run.activations().stream().map(Activation::id).toList());
    assertEquals(Activation.Waiting.PERSON,
        run.activation(TOKEN_1).orElseThrow().waiting());
    assertEquals(Activation.Waiting.INCIDENT,
        run.activation(OF_THE_CLOCK).orElseThrow().waiting());
    assertEquals(Optional.of(STOPPED),
        run.incident(INCIDENT).orElseThrow().detail());
    assertEquals(List.of(new RunFact.IncidentOpened(
        occurrence("system", "evt-clock"), "incident-1", OF_THE_CLOCK.value(),
        "n-ok", "Aprovar", "timer-not-evaluated", Optional.empty(),
        Optional.of(STOPPED))), opened.facts());
  }

  @Test
  void eachOriginOfTheClockAcceptsOnlyItsOwnResolution() {
    assertEquals(List.of(ResolutionKind.SKIP),
        Incident.Cause.TIMER_NOT_EVALUATED.allowed());
    assertEquals(List.of(ResolutionKind.RETRY),
        Incident.Cause.HISTORY_LIMIT.allowed());
    assertEquals("history-limit", Incident.Cause.HISTORY_LIMIT.value());
    assertTrue(Incident.Cause.HISTORY_LIMIT.comesFromBoundaryClock());
    assertFalse(Incident.Cause.TASK_EXPIRED.comesFromBoundaryClock());
    assertFalse(Incident.Cause.TASK_EXPIRED.carriesDetail());
  }

  @Test
  void theResolutionOfTheClockIncidentNeedsNoExitAndLeavesTheTask() {
    ProcessRun resolved = withClockIncident(Incident.Cause.HISTORY_LIMIT)
        .state().requestResolution(INCIDENT,
            request(ResolutionKind.RETRY, Optional.empty()), byAna("k-1"))
        .state();

    ProcessRun applied = resolved.project(new IncidentResolved(INCIDENT,
        OF_THE_CLOCK, ResolutionKind.RETRY), bySystem("evt-resolve")).state();

    assertEquals(List.of(), applied.incidents());
    assertEquals(List.of(TOKEN_1),
        applied.activations().stream().map(Activation::id).toList());
  }

  @Test
  void theTaskThatLeavesTakesTheClockIncidentWithIt() {
    ProcessRun withdrawn = withClockIncident(Incident.Cause.HISTORY_LIMIT)
        .state().project(new IncidentWithdrawn(INCIDENT, OF_THE_CLOCK,
            StepWithdrawn.Reason.PATH_ENDED), bySystem("evt-step"))
        .state();

    assertEquals(List.of(TOKEN_1),
        withdrawn.activations().stream().map(Activation::id).toList());
  }

  @Test
  void openingTheSameIncidentAgainOrAfterTheEndChangesNothing() {
    ProcessRun closed = withApprovalIncident()
        .reconcile(new Closed(Closing.Cause.CANCELLED, Optional.empty(),
            Optional.empty()), bySystem("evt-closed"))
        .state();
    IncidentOpened again = new IncidentOpened(INCIDENT, TOKEN_1, "n-ok",
        "Aprovar", Incident.Cause.TASK_EXPIRED, Optional.empty(),
        Optional.empty());

    assertTrue(withApprovalIncident().project(again, bySystem("evt-again"))
        .isEmpty());
    assertTrue(closed.project(again, bySystem("evt-late")).isEmpty());
  }

  @Test
  void theResolutionIsRecordedAndGoesToTheWorker() {
    Change<ProcessRun> requested = withApprovalIncident().requestResolution(
        INCIDENT, new ResolutionRequest(ResolutionKind.CONFIRM,
            Optional.of("x-no"), Map.of("f-note", "faltou nota"),
            Optional.empty(), Optional.of("revisto")),
        byAna("k-resolve"));

    Incident resolved = requested.state().incident(INCIDENT).orElseThrow();
    assertEquals(Incident.State.RESOLVED, resolved.state());
    assertEquals(List.of(), resolved.allowedResolutions());
    assertEquals(List.of(new RunFact.IncidentResolutionRequested(
        occurrence("p-ana", "k-resolve"), "incident-1", "token-1", "confirm",
        Optional.of("x-no"), Map.of("f-note", "faltou nota"),
        Optional.empty(), Optional.of("revisto"))), requested.facts());
    assertEquals("run.incident-resolution-requested.v1",
        requested.facts().get(0).type());
    assertEquals(new ResolutionReceipt(INCIDENT, ResolutionKind.CONFIRM, NOW),
        requested.state().resolutionReceipt(INCIDENT));
  }

  @Test
  void theReassignmentTakesTheChosenAssignee() {
    TaskAssignee role = new TaskAssignee(TaskAssignee.Kind.ROLE, "r-fin");
    Change<ProcessRun> requested = withApprovalIncident().requestResolution(
        INCIDENT, new ResolutionRequest(ResolutionKind.REASSIGN,
            Optional.empty(), Map.of(), Optional.of(role), Optional.empty()),
        byAna("k-reassign"));

    assertEquals(Optional.of(role), requested.state().incident(INCIDENT)
        .flatMap(Incident::resolution).orElseThrow().assignee());
  }

  @Test
  void aSecondResolutionOfTheSameIncidentIsRefused() {
    ProcessRun resolved = withApprovalIncident().requestResolution(INCIDENT,
        request(ResolutionKind.RETRY, Optional.empty()), byAna("k-1"))
        .state();

    RunError refused = assertRefused(RunError.Code.INCIDENT_RESOLVED,
        () -> resolved.requestResolution(INCIDENT,
            request(ResolutionKind.SKIP, Optional.of("x-ok")), byAna("k-2")));
    assertEquals("O incidente já foi resolvido.", refused.getMessage());
  }

  @Test
  void aResolutionTheOriginDoesNotAcceptIsRefused() {
    ProcessRun run = withCapacityIncident();

    RunError refused = assertRefused(RunError.Code.RESOLUTION_NOT_ALLOWED,
        () -> run.requestResolution(INCIDENT,
            request(ResolutionKind.CONFIRM, Optional.empty()), byAna("k-1")));
    assertEquals("O incidente não aceita essa resolução.",
        refused.getMessage());
  }

  @Test
  void aResolutionInThePauseOrAfterTheEndIsRefused() {
    ProcessRun pausing = withApprovalIncident()
        .requestPause(Optional.empty(), byAna("k-pause")).state();
    ProcessRun paused = pausing
        .reconcile(new Paused(), bySystem("evt-paused")).state();
    ProcessRun closed = withApprovalIncident()
        .reconcile(new Closed(Closing.Cause.CANCELLED, Optional.empty(),
            Optional.empty()), bySystem("evt-closed"))
        .state();
    ResolutionRequest retry = request(ResolutionKind.RETRY, Optional.empty());

    assertRefused(RunError.Code.RUN_PAUSED,
        () -> pausing.requestResolution(INCIDENT, retry, byAna("k-1")));
    assertRefused(RunError.Code.RUN_PAUSED,
        () -> paused.requestResolution(INCIDENT, retry, byAna("k-1")));
    assertRefused(RunError.Code.RUN_CLOSED,
        () -> closed.requestResolution(INCIDENT, retry, byAna("k-1")));
    assertRefused(RunError.Code.NOT_FOUND,
        () -> withApprovalIncident().requestResolution(
            new IncidentId("incident-9"), retry, byAna("k-1")));
  }

  @Test
  void theExitTheValuesAndTheAssigneeHaveToFitTheResolution() {
    ProcessRun approval = withApprovalIncident();
    ProcessRun capacity = withCapacityIncident();
    TaskAssignee person = new TaskAssignee(TaskAssignee.Kind.PERSON, "p-1");

    assertInvalid("Escolha a saída da etapa.", () -> approval
        .requestResolution(INCIDENT,
            request(ResolutionKind.SKIP, Optional.empty()), byAna("k")));
    assertInvalid("A etapa não tem essa saída.", () -> approval
        .requestResolution(INCIDENT,
            request(ResolutionKind.CONFIRM, Optional.of("x-late")),
            byAna("k")));
    assertInvalid("Essa resolução não escolhe saída.", () -> approval
        .requestResolution(INCIDENT,
            request(ResolutionKind.RETRY, Optional.of("x-ok")), byAna("k")));
    assertInvalid("Essa resolução não escolhe saída.", () -> capacity
        .requestResolution(INCIDENT,
            request(ResolutionKind.SKIP, Optional.of("x-ok")), byAna("k")));
    assertInvalid("Só a confirmação leva valores.", () -> approval
        .requestResolution(INCIDENT, new ResolutionRequest(
            ResolutionKind.RETRY, Optional.empty(), Map.of("f-note", "x"),
            Optional.empty(), Optional.empty()), byAna("k")));
    assertInvalid("Só a reatribuição leva responsável.", () -> approval
        .requestResolution(INCIDENT, new ResolutionRequest(
            ResolutionKind.RETRY, Optional.empty(), Map.of(),
            Optional.of(person), Optional.empty()), byAna("k")));
  }

  @Test
  void theRefusalOfTheEngineOpensTheIncidentAgain() {
    ProcessRun resolved = withApprovalIncident().requestResolution(INCIDENT,
        request(ResolutionKind.SKIP, Optional.of("x-ok")), byAna("k-1"))
        .state();

    Change<ProcessRun> rejected = resolved.rejectResolution(INCIDENT,
        new ResolutionVerdict.Rejected(
            ResolutionVerdict.Rejected.Reason.INVALID_RESOLUTION,
            Optional.of("Preencha a nota.")),
        bySystem("evt-resolve"));

    assertEquals(Incident.State.OPEN,
        rejected.state().incident(INCIDENT).orElseThrow().state());
    assertEquals(List.of(new RunFact.IncidentResolutionRejected(
        occurrence("system", "evt-resolve"), "incident-1",
        "invalid_resolution", Optional.of("Preencha a nota."))),
        rejected.facts());
    assertEquals("run.incident-resolution-rejected.v1",
        rejected.facts().get(0).type());
  }

  @Test
  void theRefusalOfAnIncidentThatIsNotResolvedOnlyRecordsTheFact() {
    ResolutionVerdict.Rejected closedRun = new ResolutionVerdict.Rejected(
        ResolutionVerdict.Rejected.Reason.RUN_CLOSED, Optional.empty());
    ProcessRun open = withApprovalIncident();

    Change<ProcessRun> rejected = open.rejectResolution(INCIDENT, closedRun,
        bySystem("evt-resolve"));

    assertEquals(open, rejected.state());
    assertEquals(1, rejected.facts().size());
  }

  @Test
  void theAppliedResolutionTakesTheIncidentOutOfTheRun() {
    ProcessRun resolved = withApprovalIncident().requestResolution(INCIDENT,
        request(ResolutionKind.RETRY, Optional.empty()), byAna("k-1"))
        .state();

    Change<ProcessRun> applied = resolved.project(new IncidentResolved(
        INCIDENT, TOKEN_1, ResolutionKind.RETRY), bySystem("evt-resolve"));

    assertEquals(List.of(), applied.state().incidents());
    assertEquals(List.of(), applied.state().activations());
    assertEquals(List.of(new RunFact.IncidentResolved(
        occurrence("system", "evt-resolve"), "incident-1", "token-1",
        "retry")), applied.facts());
    assertEquals("run.incident-resolved.v1", applied.facts().get(0).type());
    assertTrue(applied.state().project(new IncidentResolved(INCIDENT,
        TOKEN_1, ResolutionKind.RETRY), bySystem("evt-again")).isEmpty());
  }

  @Test
  void theIncidentClosesWhenItsStepLeavesByAnotherPath() {
    ProcessRun resolved = withApprovalIncident().requestResolution(INCIDENT,
        request(ResolutionKind.RETRY, Optional.empty()), byAna("k-1"))
        .state();

    Change<ProcessRun> withdrawn = resolved.project(new IncidentWithdrawn(
        INCIDENT, TOKEN_1, StepWithdrawn.Reason.INTERRUPTED),
        bySystem("evt-step"));

    Incident closed = withdrawn.state().incident(INCIDENT).orElseThrow();
    assertEquals(Incident.State.CLOSED, closed.state());
    assertEquals(Optional.empty(), closed.resolution());
    assertEquals(List.of(), withdrawn.state().activations());
    assertEquals(List.of(new RunFact.IncidentWithdrawn(
        occurrence("system", "evt-step"), "incident-1", "token-1",
        "interrupted")), withdrawn.facts());
    assertEquals("run.incident-withdrawn.v1",
        withdrawn.facts().get(0).type());
    assertTrue(activeRun().project(new IncidentWithdrawn(INCIDENT, TOKEN_1,
        StepWithdrawn.Reason.PATH_ENDED), bySystem("evt-step")).isEmpty());
    ProcessRun rejected = withdrawn.state().rejectResolution(INCIDENT,
        new ResolutionVerdict.Rejected(
            ResolutionVerdict.Rejected.Reason.INCIDENT_RESOLVED,
            Optional.empty()),
        bySystem("evt-resolve")).state();
    assertEquals(Incident.State.CLOSED,
        rejected.incident(INCIDENT).orElseThrow().state());
  }

  @Test
  void theEndOfTheRunClosesTheOpenIncidentsAndKeepsTheResolvedOnes() {
    ProcessRun withTwo = withApprovalIncident()
        .project(new MilestoneReached(new ActivationId("milestone-2"), "n-2",
            "Outra", MILESTONE_KEY), bySystem("evt-2"))
        .state()
        .project(new IncidentOpened(new IncidentId("incident-2"),
            new ActivationId("milestone-2"), "n-2", "Outra",
            Incident.Cause.CAPACITY_EXPIRED, Optional.of(MILESTONE_KEY),
            Optional.empty()), bySystem("evt-3"))
        .state()
        .requestResolution(new IncidentId("incident-2"),
            request(ResolutionKind.SKIP, Optional.empty()), byAna("k-2"))
        .state();

    ProcessRun closed = withTwo
        .reconcile(new Closed(Closing.Cause.CANCELLED, Optional.empty(),
            Optional.empty()), bySystem("evt-closed"))
        .state();

    assertEquals(List.of(Incident.State.CLOSED, Incident.State.RESOLVED),
        closed.incidents().stream().map(Incident::state).toList());
    IncidentId second = new IncidentId("incident-2");
    ProcessRun rejected = closed.rejectResolution(second,
        new ResolutionVerdict.Rejected(
            ResolutionVerdict.Rejected.Reason.RUN_CLOSED, Optional.empty()),
        bySystem("evt-r")).state();
    assertEquals(Incident.State.RESOLVED,
        rejected.incident(second).orElseThrow().state());
  }

  @Test
  void aReceiptNeedsARecordedResolution() {
    ProcessRun run = withApprovalIncident();

    assertThrows(IllegalStateException.class,
        () -> run.resolutionReceipt(INCIDENT));
  }

  @Test
  void theIncidentKeepsItsRules() {
    IncidentResolution resolution = IncidentResolution.of(
        request(ResolutionKind.RETRY, Optional.empty()), byAna("k"), List.of(),
        Optional.empty());
    Optional<IncidentResolution> recorded = Optional.of(resolution);
    Optional<IncidentId> incident = Optional.of(INCIDENT);

    assertThrows(IllegalArgumentException.class,
        () -> new Incident(INCIDENT, TOKEN_1, "n", "N",
            Incident.Cause.CAPACITY_EXPIRED, Incident.State.OPEN, NOW,
            Optional.empty(), Optional.empty(), Optional.empty()));
    assertThrows(IllegalArgumentException.class,
        () -> new Incident(INCIDENT, TOKEN_1, "n", "N",
            Incident.Cause.TASK_EXPIRED, Incident.State.OPEN, NOW,
            Optional.empty(), Optional.empty(), recorded));
    assertThrows(IllegalArgumentException.class,
        () -> new Activation(TOKEN_1, "n", "N", Activation.Waiting.PERSON,
            Optional.empty(), Optional.empty(), Optional.empty(),
            Optional.empty(), Optional.empty(), incident));
    assertEquals(Optional.of(ResolutionKind.SKIP),
        ResolutionKind.fromValue("skip"));
    assertEquals(Optional.empty(), ResolutionKind.fromValue("other"));
    assertEquals("closed", Incident.State.CLOSED.value());
  }

  private static void assertInvalid(String message, Runnable action) {
    RunError refused = assertRefused(RunError.Code.INVALID_INPUT, action);
    assertEquals(message, refused.getMessage());
  }

  @Test
  void theConfirmationDoesNotTakeAFile() {
    TaskForm form = new TaskForm(TaskForm.StepKind.TASK,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(),
        List.of(
            new TaskForm.FormField("f-file", "Contrato",
                TaskForm.FieldType.FILE, false, List.of(), Optional.empty(),
                Optional.empty(), Optional.empty(), List.of(),
                Optional.of(new FileRules(List.of("pdf"), 1000))),
            new TaskForm.FormField("f-note", "Nota", TaskForm.FieldType.TEXT,
                false, List.of())),
        Map.of());
    ProcessRun run = activeRun()
        .project(new StepOpened(TOKEN_1, "n-ok", "Aprovar", form,
            Optional.empty(), Optional.of(NOW)), bySystem("evt-open"))
        .state()
        .project(new IncidentOpened(INCIDENT, TOKEN_1, "n-ok", "Aprovar",
            Incident.Cause.TASK_EXPIRED, Optional.empty(), Optional.of(form)),
            bySystem("evt-expired"))
        .state();
    Map<String, Object> empty = new HashMap<>();
    empty.put("f-file", null);
    empty.put("f-note", "ok");

    assertInvalid("A confirmação não recebe arquivo. Repita a etapa para "
        + "reabrir a tarefa e enviar o arquivo nela.",
        () -> run.requestResolution(INCIDENT,
            confirmation(Map.of("f-file", "f-1")), byAna("k-file")));
    assertEquals(Incident.State.RESOLVED,
        run.requestResolution(INCIDENT, confirmation(empty), byAna("k-ok"))
            .state().incident(INCIDENT).orElseThrow().state());
  }

  private static ResolutionRequest confirmation(Map<String, Object> values) {
    return new ResolutionRequest(ResolutionKind.CONFIRM, Optional.empty(),
        values, Optional.empty(), Optional.empty());
  }

  private static ProcessRun withGroupIncident(TaskForm form) {
    return activeRun()
        .project(new StepOpened(TOKEN_1, "n-ok", "Aprovar", form,
            Optional.empty(), Optional.of(NOW)), bySystem("evt-open"))
        .state()
        .project(new IncidentOpened(INCIDENT, TOKEN_1, "n-ok", "Aprovar",
            Incident.Cause.TASK_EXPIRED, Optional.empty(), Optional.of(form)),
            bySystem("evt-expired"))
        .state();
  }

  private static TaskForm formWithAGroup() {
    TaskForm.FormField note = new TaskForm.FormField("s-note", "Nota",
        TaskForm.FieldType.LONG_TEXT, false, List.of());
    TaskForm.FormField document = new TaskForm.FormField("s-doc", "Contrato",
        TaskForm.FieldType.FILE, false, List.of(), Optional.empty(),
        Optional.empty(), Optional.empty(), List.of(),
        Optional.of(new FileRules(List.of("pdf"), 1000)));
    return new TaskForm(TaskForm.StepKind.TASK, TaskForm.Resolution.COMPLETE,
        List.of(), List.of(),
        List.of(new TaskForm.FormField("g-members", "Sócios",
            TaskForm.FieldType.GROUP, false, List.of(), Optional.empty(),
            Optional.empty(), Optional.empty(), List.of(note, document))),
        Map.of());
  }

  private static ResolutionRequest rows(String subfield, Object value) {
    return confirmation(
        Map.of("g-members", List.of(Map.of(subfield, value))));
  }

  @Test
  void theConfirmationDoesNotTakeAFileInACell() {
    ProcessRun run = withGroupIncident(formWithAGroup());

    assertInvalid("A confirmação não recebe arquivo. Repita a etapa para "
        + "reabrir a tarefa e enviar o arquivo nela.",
        () -> run.requestResolution(INCIDENT, rows("s-doc", "f-1"),
            byAna("k-cell-file")));
  }

  @Test
  void theConfirmationRefusesAGroupAboveTheSizeLimit() {
    ProcessRun run = withGroupIncident(formWithAGroup());

    assertInvalid("O grupo Sócios tem dados demais.",
        () -> run.requestResolution(INCIDENT,
            rows("s-note", "a".repeat(GroupSize.MAX_BYTES)),
            byAna("k-big")));
    assertEquals(Incident.State.RESOLVED,
        run.requestResolution(INCIDENT, rows("s-note", "a".repeat(1000)),
            byAna("k-fits")).state().incident(INCIDENT).orElseThrow()
            .state());
  }
}
