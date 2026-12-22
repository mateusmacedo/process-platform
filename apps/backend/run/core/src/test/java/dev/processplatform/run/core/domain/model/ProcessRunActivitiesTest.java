package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.NOW;
import static dev.processplatform.run.core.RunSamples.TOKEN_1;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static dev.processplatform.run.core.RunSamples.simpleForm;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.InterpreterEffect.ActivityCompleted;
import dev.processplatform.run.core.domain.model.InterpreterEffect.ActivityStarted;
import dev.processplatform.run.core.domain.model.InterpreterEffect.IncidentOpened;
import dev.processplatform.run.core.domain.model.InterpreterEffect.StepWithdrawn;

/**
 * A etapa que espera a atividade do worker Go (ADR 0044): a ativação
 * {@code activity} com o título, o fim com o resumo do efeito, a retirada e o
 * incidente com o motivo do worker.
 */
class ProcessRunActivitiesTest {

  private static final Incident.Detail SECRET = new Incident.Detail(
      Optional.of("secret_missing"), "A conexão não tem o segredo.");

  private static ActivityStarted started() {
    return new ActivityStarted(TOKEN_1, "reg", "Registrar", "http.request.v1",
        "Requisição HTTP", "ERP", "w-1/r-1/token-1/1");
  }

  private static ProcessRun waiting() {
    return activeRun().project(started(), bySystem("evt-1")).state();
  }

  @Test
  void theStepWaitsForTheActivityWithItsTitle() {
    Change<ProcessRun> change = activeRun().project(started(),
        bySystem("evt-1"));

    assertEquals(List.of(Activation.ofActivity(TOKEN_1, "reg", "Registrar",
        "Requisição HTTP")), change.state().activations());
    assertEquals(List.of(new RunFact.ActivityStarted(
        occurrence("system", "evt-1"), "token-1", "reg", "Registrar",
        "http.request.v1", "Requisição HTTP", "ERP", "w-1/r-1/token-1/1")),
        change.facts());
    assertEquals(Activation.Waiting.ACTIVITY,
        change.state().activations().get(0).waiting());
  }

  @Test
  void theSameActivityStartedAgainChangesNothing() {
    Change<ProcessRun> again = waiting().project(started(),
        bySystem("evt-1"));

    assertEquals(List.of(), again.facts());
  }

  @Test
  void theEndOfTheActivityLeavesTheActivationWithTheSummary() {
    Change<ProcessRun> ended = waiting().project(
        new ActivityCompleted(TOKEN_1, "HTTP 201"), bySystem("evt-2"));
    Change<ProcessRun> unknown = activeRun().project(
        new ActivityCompleted(TOKEN_1, "HTTP 201"), bySystem("evt-2"));

    assertEquals(List.of(), ended.state().activations());
    assertEquals(List.of(new RunFact.ActivityCompleted(
        occurrence("system", "evt-2"), "token-1", "reg", "Registrar",
        "Requisição HTTP", "HTTP 201")), ended.facts());
    assertEquals(List.of(), unknown.facts());
  }

  @Test
  void theStepThatLeavesByAnotherWayIsWithdrawnOnlyOnTheTimeline() {
    Change<ProcessRun> withdrawn = waiting().project(new StepWithdrawn(
        TOKEN_1, "reg", "Registrar", StepWithdrawn.Reason.INTERRUPTED),
        bySystem("evt-3"));

    assertEquals(List.of(), withdrawn.state().activations());
    assertEquals(List.of(new RunFact.ActivityWithdrawn(
        occurrence("system", "evt-3"), "token-1", "interrupted")),
        withdrawn.facts());
  }

  @Test
  void theActivityThatFailsStopsInAnIncidentWithTheDetailOfTheWorker() {
    Change<ProcessRun> stopped = waiting().project(new IncidentOpened(
        new IncidentId("incident-1"), TOKEN_1, "reg", "Registrar",
        Incident.Cause.ACTIVITY_FAILED, Optional.empty(),
        Optional.of(simpleForm()), Optional.of(SECRET)), bySystem("evt-4"));

    Incident incident = stopped.state().incidents().get(0);
    assertEquals(Optional.of(SECRET), incident.detail());
    assertEquals(List.of(ResolutionKind.RETRY, ResolutionKind.SKIP,
        ResolutionKind.CONFIRM), incident.allowedResolutions());
    assertEquals(Activation.Waiting.INCIDENT,
        stopped.state().activations().get(0).waiting());
    assertEquals(List.of(new RunFact.IncidentOpened(
        occurrence("system", "evt-4"), "incident-1", "token-1", "reg",
        "Registrar", "activity-failed", Optional.empty(), Optional.of(SECRET))),
        stopped.facts());
  }

  @Test
  void theUncertainEffectAcceptsOnlyConfirmAndRetry() {
    Incident uncertain = Incident.opened(new IncidentId("incident-1"),
        TOKEN_1, "reg", "Registrar", Incident.Cause.UNCERTAIN_EFFECT,
        Optional.empty(), Optional.of(simpleForm()),
        Optional.of(new Incident.Detail(Optional.empty(), "Sem resposta.")),
        NOW);

    assertEquals(List.of(ResolutionKind.CONFIRM, ResolutionKind.RETRY),
        uncertain.allowedResolutions());
    assertTrue(Incident.Cause.UNCERTAIN_EFFECT.comesFromActivity());
    assertEquals(uncertain.detail(), uncertain.closed().detail());
  }

  @Test
  void onlyTheIncidentOfTheActivityCarriesTheDetailAndOnlyItsActivationTheTitle() {
    Optional<Incident.Detail> detail = Optional.of(SECRET);
    Optional<Incident.Detail> none = Optional.empty();
    Optional<TaskForm> form = Optional.of(simpleForm());
    Optional<String> noMilestone = Optional.empty();
    IncidentId incident = new IncidentId("incident-1");
    Optional<String> code = Optional.of("x");

    assertThrows(IllegalArgumentException.class,
        () -> Incident.opened(incident, TOKEN_1, "reg", "Registrar",
            Incident.Cause.TASK_EXPIRED, noMilestone, form, detail, NOW));
    assertThrows(IllegalArgumentException.class,
        () -> Incident.opened(incident, TOKEN_1, "reg", "Registrar",
            Incident.Cause.ACTIVITY_FAILED, noMilestone, form, none, NOW));
    assertThrows(IllegalArgumentException.class,
        () -> new Incident.Detail(code, " "));
    assertThrows(IllegalArgumentException.class,
        () -> Activation.ofActivity(TOKEN_1, "reg", "Registrar", " "));
  }
}
