package dev.processplatform.run.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.Activation;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.IncidentId;

/**
 * A etapa que espera a atividade do worker Go e o incidente dela gravados no
 * item da execução (ADR 0044): o título e o motivo voltam como foram, e o
 * que falta sai do JSON.
 */
class ActivityPartsTest {

  private static final Instant OPENED = Instant
      .parse("2026-12-10T11:30:00Z");

  private static Incident incident(Incident.Cause cause,
      Optional<Incident.Detail> detail) {
    return new Incident(new IncidentId("incident-1"),
        new ActivationId("token-1"), "reg", "Registrar", cause,
        Incident.State.OPEN, OPENED, Optional.empty(), Optional.empty(),
        Optional.empty(), detail);
  }

  @Test
  void readsBackTheStepThatWaitsForTheActivityWithItsTitle() {
    Activation waiting = new Activation(new ActivationId("token-1"), "reg",
        "Registrar", Activation.Waiting.ACTIVITY, Optional.empty(),
        Optional.empty(), Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.of("Requisição HTTP"));

    String stored = RunParts.activations(List.of(waiting));

    assertTrue(stored.contains("\"activityTitle\":\"Requisição HTTP\""),
        stored);
    assertEquals(List.of(waiting), RunParts.activations(stored));
  }

  @Test
  void readsBackTheDetailOfTheIncidentWithAndWithoutTheCode() {
    Incident failed = incident(Incident.Cause.ACTIVITY_FAILED,
        Optional.of(new Incident.Detail(Optional.of("secret_missing"),
            "Sem segredo.")));
    Incident uncertain = incident(Incident.Cause.UNCERTAIN_EFFECT,
        Optional.of(new Incident.Detail(Optional.empty(), "Sem resposta.")));

    String stored = RunParts.incidents(List.of(failed, uncertain));

    assertTrue(stored.contains("\"detail\":{\"code\":\"secret_missing\""),
        stored);
    assertTrue(stored.contains("\"detail\":{\"message\":\"Sem resposta.\"}"),
        stored);
    assertEquals(List.of(failed, uncertain), RunParts.incidents(stored));
  }

  @Test
  void theIncidentOfAnotherCauseLeavesTheDetailOutOfTheJson() {
    Incident expired = incident(Incident.Cause.TASK_EXPIRED,
        Optional.empty());

    String stored = RunParts.incident(expired);

    assertFalse(stored.contains("detail"), stored);
    assertEquals(expired, RunParts.incident(stored));
  }
}
