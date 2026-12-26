package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.TOKEN_1;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.approvalForm;
import static dev.processplatform.run.core.RunSamples.assertRefused;
import static dev.processplatform.run.core.RunSamples.byAna;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.RepetitionEnding;
import dev.processplatform.process.graph.domain.model.StepInstance;
import dev.processplatform.process.graph.domain.model.StepRepetition.Mode;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.InterpreterEffect.Finished;
import dev.processplatform.run.core.domain.model.InterpreterEffect.IncidentOpened;
import dev.processplatform.run.core.domain.model.InterpreterEffect.RepetitionEffect;
import dev.processplatform.run.core.domain.model.InterpreterEffect.RepetitionEnded;
import dev.processplatform.run.core.domain.model.InterpreterEffect.RepetitionProblem;
import dev.processplatform.run.core.domain.model.InterpreterEffect.RepetitionStarted;
import dev.processplatform.run.core.domain.model.InterpreterEffect.StepOpened;
import dev.processplatform.run.core.domain.model.InterpreterEffect.StepWithdrawn;

/**
 * A etapa que se repete na execução: o que entra na linha do tempo, a tarefa
 * que a condição de conclusão retira e os incidentes dela.
 */
class ProcessRunRepetitionTest {

  private static final IncidentId INCIDENT = new IncidentId("incident-1");
  private static final RepetitionStarted STARTED = new RepetitionStarted(
      "n-ok", "Aprovar", Mode.PARALLEL, 3);

  private static TaskForm instanceForm() {
    TaskForm form = approvalForm();
    return new TaskForm(form.kind(), form.resolution(), form.choices(),
        form.exceptions(), form.fields(), form.initialValues(), form.item(),
        form.description(), form.briefing(),
        Optional.of(new StepInstance(Mode.PARALLEL, 1, 3, null)));
  }

  private static ProcessRun withInstance() {
    return activeRun().project(new StepOpened(TOKEN_1, "n-ok", "Aprovar",
        instanceForm(), Optional.empty(), Optional.empty()),
        bySystem("evt-1")).state();
  }

  private static ProcessRun expired(TaskForm form) {
    return activeRun().project(new IncidentOpened(INCIDENT, TOKEN_1, "n-ok",
        "Aprovar", Incident.Cause.TASK_EXPIRED, Optional.empty(),
        Optional.of(form)), bySystem("evt-1")).state();
  }

  private static ResolutionRequest asking(ResolutionKind kind,
      Optional<String> exit) {
    return new ResolutionRequest(kind, exit, Map.of(), Optional.empty(),
        Optional.empty());
  }

  @Test
  void theStartTheEndAndTheProblemGoToTheTimeline() {
    ProcessRun run = activeRun();

    Change<ProcessRun> started = run.project(STARTED, bySystem("evt-1"));
    Change<ProcessRun> ended = run.project(new RepetitionEnded("n-ok",
        "Aprovar", Mode.PARALLEL, 3, 2, 1,
        RepetitionEnding.COMPLETION_CONDITION), bySystem("evt-2"));
    Change<ProcessRun> problem = run.project(new RepetitionProblem("n-ok",
        "Aprovar", "repeticao.total > x", "O nome x não existe."),
        bySystem("evt-3"));

    assertEquals(List.of(new RunFact.RepetitionStarted(
        occurrence("system", "evt-1"), "n-ok", "Aprovar", "parallel", 3)),
        started.facts());
    assertEquals(List.of(new RunFact.RepetitionEnded(
        occurrence("system", "evt-2"), "n-ok", "Aprovar", "parallel", 3, 2, 1,
        "completion_condition")), ended.facts());
    assertEquals(List.of(new RunFact.RepetitionProblem(
        occurrence("system", "evt-3"), "n-ok", "Aprovar",
        "repeticao.total > x", "O nome x não existe.")), problem.facts());
    assertEquals(run, started.state());
  }

  @Test
  void eachFactNamesItsType() {
    assertEquals("run.repetition-started.v1", typeOf(STARTED));
    assertEquals("run.repetition-ended.v1",
        typeOf(new RepetitionEnded("n-ok", "Aprovar", Mode.SEQUENTIAL, 0, 0, 0,
            RepetitionEnding.ALL_INSTANCES)));
    assertEquals("run.repetition-problem.v1", typeOf(new RepetitionProblem(
        "n-ok", "Aprovar", "repeticao.total > x", "O nome x não existe.")));
  }

  private static String typeOf(RepetitionEffect effect) {
    return activeRun().project(effect, bySystem("evt-1")).facts().getFirst()
        .type();
  }

  @Test
  void theClosedRunRecordsNoRepetition() {
    ProcessRun closed = activeRun().project(
        new Finished(new Outcome(Outcome.Kind.COMPLETED, "Fim")),
        bySystem("evt-1")).state();

    assertEquals(List.of(),
        closed.project(STARTED, bySystem("evt-2")).facts());
  }

  @Test
  void theConditionWithdrawsTheTaskThatWasStillOpen() {
    Change<ProcessRun> withdrawn = withInstance().project(
        new StepWithdrawn(TOKEN_1, "n-ok", "Aprovar",
            StepWithdrawn.Reason.COMPLETION_CONDITION),
        bySystem("evt-2"));

    assertEquals(List.of(new RunFact.TaskWithdrawn(
        occurrence("system", "evt-2"), "r-1.token-1", "token-1",
        "completion_condition")), withdrawn.facts());
    assertEquals(List.of(), withdrawn.state().activations());
  }

  @Test
  void skippingAnInstanceTakesNoExit() {
    ProcessRun instance = expired(instanceForm());
    String exit = approvalForm().choices().getFirst().id();

    assertRefused(RunError.Code.INVALID_INPUT,
        () -> instance.requestResolution(INCIDENT,
            asking(ResolutionKind.SKIP, Optional.of(exit)), byAna("k-1")));
    assertEquals(1, instance.requestResolution(INCIDENT,
        asking(ResolutionKind.SKIP, Optional.empty()), byAna("k-2")).facts()
        .size());
  }

  @Test
  void confirmingAnInstanceAndSkippingAPlainStepStillAskForTheExit() {
    assertRefused(RunError.Code.INVALID_INPUT,
        () -> expired(instanceForm()).requestResolution(INCIDENT,
            asking(ResolutionKind.CONFIRM, Optional.empty()), byAna("k-1")));
    assertRefused(RunError.Code.INVALID_INPUT,
        () -> expired(approvalForm()).requestResolution(INCIDENT,
            asking(ResolutionKind.SKIP, Optional.empty()), byAna("k-2")));
  }

  @Test
  void theSourceThatWasNotReadStopsTheStepAndOnlyTakesTheRetry() {
    Incident.Detail why = new Incident.Detail(
        Optional.of("repetition_input_error"),
        "A lista da repetição não se calculou.");
    Incident incident = activeRun().project(new IncidentOpened(INCIDENT,
        TOKEN_1, "n-ok", "Aprovar", Incident.Cause.REPETITION_INPUT,
        Optional.empty(), Optional.empty(), Optional.of(why)),
        bySystem("evt-1")).state().incident(INCIDENT).orElseThrow();

    assertEquals("repetition-input", incident.cause().value());
    assertEquals(List.of(ResolutionKind.RETRY),
        incident.allowedResolutions());
    assertEquals(Optional.of(why), incident.detail());
    assertFalse(incident.cause().comesFromActivity());

    ProcessRun run = activeRun();
    IncidentOpened withoutWhy = new IncidentOpened(INCIDENT, TOKEN_1, "n-ok",
        "Aprovar", Incident.Cause.REPETITION_INPUT, Optional.empty(),
        Optional.empty());
    Authorship system = bySystem("evt-1");

    assertThrows(IllegalArgumentException.class,
        () -> run.project(withoutWhy, system));
  }
}
