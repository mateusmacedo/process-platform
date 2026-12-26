package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.TOKEN_1;
import static dev.processplatform.run.core.RunSamples.TOKEN_2;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.assertRefused;
import static dev.processplatform.run.core.RunSamples.byAna;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.InterpreterEffect.ErrorCaught;
import dev.processplatform.run.core.domain.model.InterpreterEffect.ErrorOrigin;
import dev.processplatform.run.core.domain.model.InterpreterEffect.ErrorPropagated;
import dev.processplatform.run.core.domain.model.InterpreterEffect.ErrorThrown;
import dev.processplatform.run.core.domain.model.InterpreterEffect.Finished;
import dev.processplatform.run.core.domain.model.InterpreterEffect.IncidentOpened;

/**
 * Os erros do processo na execução: o que entra na linha do tempo, o
 * incidente do erro sem captura e o efeito incerto que aceita ser registrado
 * como falha.
 */
class ProcessRunErrorsTest {

  private static final IncidentId INCIDENT = new IncidentId("incident-1");
  private static final Incident.Detail NO_STOCK = new Incident.Detail(
      Optional.of("NO_STOCK"), "O erro \"Sem estoque\" não foi capturado.");
  private static final Incident.Detail UNKNOWN_EFFECT = new Incident.Detail(
      Optional.of("no_response"), "A chamada saiu sem resposta.");

  private static IncidentOpened unhandled() {
    return new IncidentOpened(INCIDENT, TOKEN_2, "fim", "Fim com erro",
        Incident.Cause.UNHANDLED_ERROR, Optional.empty(), Optional.empty(),
        Optional.of(NO_STOCK));
  }

  private static IncidentOpened uncertain(boolean acceptsFailure) {
    return new IncidentOpened(INCIDENT, TOKEN_1, "reg", "Registrar",
        Incident.Cause.UNCERTAIN_EFFECT, Optional.empty(), Optional.empty(),
        Optional.of(UNKNOWN_EFFECT), acceptsFailure);
  }

  private static ResolutionRequest asking(ResolutionKind kind,
      Map<String, Object> values) {
    return new ResolutionRequest(kind, Optional.empty(), values,
        Optional.empty(), Optional.empty());
  }

  private static ProcessRun stopped(IncidentOpened opened) {
    return activeRun().project(opened, bySystem("evt-1")).state();
  }

  private static Incident incidentOf(ProcessRun run) {
    return run.incident(INCIDENT).orElseThrow();
  }

  @Test
  void theThrownCaughtAndPropagatedErrorsGoToTheTimeline() {
    ProcessRun run = activeRun();

    Change<ProcessRun> thrown = run.project(new ErrorThrown("fim", "Fim",
        Optional.of("NO_STOCK"), "Sem estoque", ErrorOrigin.EVENT),
        bySystem("evt-1"));
    Change<ProcessRun> caught = run.project(new ErrorCaught("sub",
        "Separar", "sem-estoque", "Sem estoque", Optional.empty(), true),
        bySystem("evt-2"));
    Change<ProcessRun> propagated = run.project(
        new ErrorPropagated(Optional.of("NO_STOCK"), "Sem estoque"),
        bySystem("evt-3"));

    assertEquals(List.of(new RunFact.ErrorThrown(
        occurrence("system", "evt-1"), "fim", "Fim",
        Optional.of("NO_STOCK"), "Sem estoque", "event")), thrown.facts());
    assertEquals(List.of(new RunFact.ErrorCaught(
        occurrence("system", "evt-2"), "sub", "Separar", "sem-estoque",
        "Sem estoque", Optional.empty(), true)), caught.facts());
    assertEquals(List.of(new RunFact.ErrorPropagated(
        occurrence("system", "evt-3"), Optional.of("NO_STOCK"),
        "Sem estoque")), propagated.facts());
    assertEquals(run.activations(), thrown.state().activations());
    assertEquals("run.error-thrown.v1", thrown.facts().get(0).type());
    assertEquals("run.error-caught.v1", caught.facts().get(0).type());
    assertEquals("run.error-propagated.v1", propagated.facts().get(0).type());
  }

  @Test
  void theClosedRunDoesNotRecordErrors() {
    ProcessRun closed = activeRun().project(
        new Finished(new Outcome(Outcome.Kind.COMPLETED, "Fim")),
        bySystem("evt-1")).state();

    Change<ProcessRun> late = closed.project(
        new ErrorPropagated(Optional.empty(), "Sem estoque"),
        bySystem("evt-2"));

    assertEquals(List.of(), late.facts());
  }

  @Test
  void theUnhandledErrorWaitsOnlyForTheConfirmationWithoutValues() {
    ProcessRun run = stopped(unhandled());

    assertEquals(List.of(ResolutionKind.CONFIRM),
        incidentOf(run).allowedResolutions());
    assertEquals(Optional.of(NO_STOCK), incidentOf(run).detail());
    assertRefused(RunError.Code.INVALID_INPUT, () -> run.requestResolution(
        INCIDENT, asking(ResolutionKind.CONFIRM, Map.of("f-note", "x")),
        byAna("k-1")));
    Change<ProcessRun> confirmed = run.requestResolution(INCIDENT,
        asking(ResolutionKind.CONFIRM, Map.of()), byAna("k-2"));
    assertEquals(1, confirmed.facts().size());
  }

  @Test
  void theUncertainEffectIsRegisteredAsFailureOnlyWhenOffered() {
    ProcessRun offered = stopped(uncertain(true));
    ProcessRun plain = stopped(uncertain(false));

    assertEquals(List.of(ResolutionKind.CONFIRM, ResolutionKind.RETRY,
        ResolutionKind.FAIL), incidentOf(offered).allowedResolutions());
    assertEquals(List.of(ResolutionKind.CONFIRM, ResolutionKind.RETRY),
        incidentOf(plain).allowedResolutions());
    assertRefused(RunError.Code.RESOLUTION_NOT_ALLOWED,
        () -> plain.requestResolution(INCIDENT,
            asking(ResolutionKind.FAIL, Map.of()), byAna("k-1")));
    assertRefused(RunError.Code.INVALID_INPUT,
        () -> offered.requestResolution(INCIDENT,
            asking(ResolutionKind.FAIL, Map.of("f-note", "x")),
            byAna("k-2")));
    Change<ProcessRun> asked = offered.requestResolution(INCIDENT,
        asking(ResolutionKind.FAIL, Map.of()), byAna("k-3"));
    assertEquals(List.of(), incidentOf(asked.state()).allowedResolutions());
  }

  @Test
  void onlyTheUncertainEffectOffersTheFailureAndOnlySomeCausesHaveDetail() {
    Instant openedAt = bySystem("evt-1").at();
    Optional<String> noMilestone = Optional.empty();
    Optional<TaskForm> noForm = Optional.empty();
    Optional<Incident.Detail> noDetail = Optional.empty();
    Incident failed = Incident.opened(INCIDENT, TOKEN_1, "reg", "Registrar",
        Incident.Cause.ACTIVITY_FAILED, noMilestone, noForm,
        Optional.of(UNKNOWN_EFFECT), openedAt);

    assertThrows(IllegalArgumentException.class, failed::acceptingFailure);
    assertThrows(IllegalArgumentException.class,
        () -> Incident.opened(INCIDENT, TOKEN_1, "reg", "Registrar",
            Incident.Cause.UNHANDLED_ERROR, noMilestone, noForm, noDetail,
            openedAt));
  }

  @Test
  void theCycleThatPassedTheLimitSaysWhyAndOnlyTakesTheRetry() {
    ProcessRun run = stopped(new IncidentOpened(INCIDENT, TOKEN_1, "voltar",
        "Voltar", Incident.Cause.CYCLE_LIMIT, Optional.empty(),
        Optional.empty(), Optional.of(new Incident.Detail(Optional.empty(),
            "O ciclo passou 100 vezes por \"Voltar\" sem seguir adiante."))));

    assertEquals(List.of(ResolutionKind.RETRY),
        incidentOf(run).cause().allowed());
    assertTrue(incidentOf(run).detail().isPresent());
    assertFalse(Incident.Cause.CYCLE_LIMIT.comesFromActivity());
  }
}
