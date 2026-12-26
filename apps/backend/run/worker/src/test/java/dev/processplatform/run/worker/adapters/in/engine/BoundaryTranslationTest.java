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
import dev.processplatform.run.core.domain.model.BoundaryFiring;
import dev.processplatform.run.core.domain.model.BoundaryRef;
import dev.processplatform.run.core.domain.model.InterpreterEffect;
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
    assertEquals(armed, JSON.readValue(written, EffectView.class));
  }
}
