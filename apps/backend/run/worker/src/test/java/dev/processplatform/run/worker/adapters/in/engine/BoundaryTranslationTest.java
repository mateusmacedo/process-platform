package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.ArmedBoundary;
import dev.processplatform.run.core.domain.model.BoundaryCycle;
import dev.processplatform.run.core.domain.model.BoundaryFiring;
import dev.processplatform.run.core.domain.model.BoundaryRef;
import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.core.domain.model.Termination;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ActivityCancelled;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ArmedBoundaryView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.BoundariesArmed;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.BoundaryTriggered;

class BoundaryTranslationTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String DUE_AT = "2026-12-24T12:00:00Z";
  private static final BoundaryRef DEADLINE = new BoundaryRef("prazo",
      "Prazo esgotado", "timer");

  @Test
  void theArmedBoundariesKeepTheActivationAndTheDueInstantTheyHave() {
    BoundariesArmed armed = new BoundariesArmed(List.of(
        new ArmedBoundaryView("aprovar", "token-1", "prazo", "Prazo esgotado",
            "timer", true, DUE_AT),
        new ArmedBoundaryView("sub", null, "aviso", "Aviso", "message", false,
            null)));

    assertEquals(new InterpreterEffect.BoundariesArmed(List.of(
        new ArmedBoundary("aprovar",
            Optional.of(new ActivationId("token-1")), DEADLINE, true,
            Optional.of(Instant.parse(DUE_AT))),
        new ArmedBoundary("sub", Optional.empty(),
            new BoundaryRef("aviso", "Aviso", "message"), false,
            Optional.empty()))),
        BoundaryTranslation.effectOf(armed));
  }

  @Test
  void theFiringKeepsTheThreeInstantsOfTheClock() {
    BoundaryTriggered fired = new BoundaryTriggered("aprovar", "Aprovar",
        "prazo", "Prazo esgotado", "timer", true, DUE_AT,
        "2026-12-24T11:00:00Z", "2026-12-24T12:00:01Z", 2);

    assertEquals(new InterpreterEffect.BoundaryTriggered("aprovar", "Aprovar",
        DEADLINE, true,
        new BoundaryFiring(Instant.parse(DUE_AT),
            Instant.parse("2026-12-24T11:00:00Z"),
            Instant.parse("2026-12-24T12:00:01Z")),
        2), BoundaryTranslation.effectOf(fired));
  }

  @Test
  void theCycleKeepsTheOccurrenceTheBoundaryWaitsForAndTheOneThatFired() {
    String start = "2026-12-24T10:00:00Z";
    BoundariesArmed armed = new BoundariesArmed(
        List.of(new ArmedBoundaryView("aprovar", "token-1", "aviso", "Aviso",
            "timer", false, DUE_AT,
            new BoundaryCycleView("R5/PT1H", 2, start))));
    BoundaryTriggered fired = new BoundaryTriggered("aprovar", "Aprovar",
        "aviso", "Aviso", "timer", false, DUE_AT, start, DUE_AT, 0, 2);

    BoundaryRef warning = new BoundaryRef("aviso", "Aviso", "timer");
    assertEquals(
        new InterpreterEffect.BoundariesArmed(List.of(new ArmedBoundary(
            "aprovar", Optional.of(new ActivationId("token-1")), warning,
            false, Optional.of(Instant.parse(DUE_AT)), Optional.of(
                new BoundaryCycle("R5/PT1H", 2, Instant.parse(start)))))),
        BoundaryTranslation.effectOf(armed));
    assertEquals(new InterpreterEffect.BoundaryTriggered("aprovar", "Aprovar",
        warning, false,
        new BoundaryFiring(Instant.parse(DUE_AT), Instant.parse(start),
            Instant.parse(DUE_AT), Optional.of(2)),
        0), BoundaryTranslation.effectOf(fired));
  }

  @Test
  void theCancelledActivitySaysWhichBoundaryStoppedIt() {
    ActivityCancelled cancelled = new ActivityCancelled("token-1", "cobrar",
        "Cobrar", "Requisição HTTP", null, "prazo", "Prazo esgotado",
        "timer");

    assertEquals(
        new InterpreterEffect.ActivityCancelled(new ActivationId("token-1"),
            "cobrar", "Cobrar", "Requisição HTTP", Optional.empty(),
            Optional.of(DEADLINE)),
        BoundaryTranslation.effectOf(cancelled));
  }

  @Test
  void theCancelledActivitySaysWhichTerminateEndStoppedIt()
      throws JsonProcessingException {
    ActivityCancelled cancelled = new ActivityCancelled("token-1", "cobrar",
        "Cobrar", "Requisição HTTP",
        new EffectView.TerminationView("x", "Encerrar tudo"));
    String written = JSON.writeValueAsString(cancelled);

    assertEquals(
        new InterpreterEffect.ActivityCancelled(new ActivationId("token-1"),
            "cobrar", "Cobrar", "Requisição HTTP", Optional.empty(),
            Optional.empty(),
            Optional.of(new Termination("x", "Encerrar tudo"))),
        BoundaryTranslation.effectOf(cancelled));
    assertFalse(written.contains("exception"));
    assertFalse(written.contains("trigger"));
    assertEquals(cancelled, JSON.readValue(written, EffectView.class));
  }

  @Test
  void theCancellationRecordedBeforeTheBoundariesIsStillRead()
      throws JsonProcessingException {
    ActivityCancelled recorded = (ActivityCancelled) JSON.readValue(
        "{\"type\":\"activity-cancelled\",\"activation\":\"token-1\","
            + "\"step\":\"cobrar\",\"stepName\":\"Cobrar\","
            + "\"activityTitle\":\"Requisição HTTP\","
            + "\"messageName\":\"cancelamento\"}",
        EffectView.class);

    assertEquals(
        new InterpreterEffect.ActivityCancelled(new ActivationId("token-1"),
            "cobrar", "Cobrar", "Requisição HTTP",
            Optional.of("cancelamento"), Optional.empty()),
        BoundaryTranslation.effectOf(recorded));
  }

  @Test
  void theBoundariesTravelInTheHistoryWithoutTheEmptyFields()
      throws JsonProcessingException {
    EffectView armed = new BoundariesArmed(
        List.of(new ArmedBoundaryView("sub", null, "aviso", "Aviso",
            "message", false, null)));

    String written = JSON.writeValueAsString(armed);

    assertFalse(written.contains("activation"));
    assertFalse(written.contains("dueAt"));
    assertFalse(written.contains("cycle"));
    assertEquals(armed, JSON.readValue(written, EffectView.class));
  }

  @Test
  void theFiringThatDoesNotRepeatIsWrittenAsBefore()
      throws JsonProcessingException {
    EffectView once = new BoundaryTriggered("aprovar", "Aprovar", "prazo",
        "Prazo esgotado", "timer", true, DUE_AT, DUE_AT, DUE_AT, 0);
    EffectView second = new BoundaryTriggered("aprovar", "Aprovar", "aviso",
        "Aviso", "timer", false, DUE_AT, DUE_AT, DUE_AT, 0, 2);

    assertFalse(JSON.writeValueAsString(once).contains("occurrence"));
    assertEquals(second,
        JSON.readValue(JSON.writeValueAsString(second), EffectView.class));
  }
}
