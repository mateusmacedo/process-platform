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
import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.core.domain.model.Outcome;
import dev.processplatform.run.core.domain.model.TerminatedScope;
import dev.processplatform.run.core.domain.model.Termination;
import dev.processplatform.run.core.domain.model.TimerFiring;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.DecisionTaken;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.Finished;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.FiringView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ScopeTerminated;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.TerminationView;

/**
 * O fim de um nível e o da execução na língua do {@code run-core}, e a forma em
 * que eles viajam no histórico.
 */
class EndTranslationTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String DUE_AT = "2026-12-24T12:00:00Z";
  private static final String FIRED_AT = "2026-12-24T12:00:02Z";
  private static final Termination END = new Termination("x", "Encerrar tudo");
  private static final Outcome CLOSED = new Outcome(Outcome.Kind.CANCELLED,
      "Cancelado");

  private static InterpreterEffect effectOf(EffectView view) {
    return EffectTranslation.effectsOf(List.of(view)).getFirst();
  }

  private static EffectView throughTheHistory(EffectView view)
      throws JsonProcessingException {
    return JSON.readValue(JSON.writeValueAsString(view), EffectView.class);
  }

  @Test
  void theEndOfTheRunSaysWhichTerminateEndClosedIt()
      throws JsonProcessingException {
    Finished byEnd = new Finished("cancelled", "Cancelado",
        new TerminationView("x", "Encerrar tudo"));

    assertEquals(new InterpreterEffect.Finished(CLOSED, Optional.of(END)),
        effectOf(byEnd));
    assertEquals(byEnd, throughTheHistory(byEnd));
  }

  @Test
  void theEndWithoutATerminateEndIsWrittenAsBefore()
      throws JsonProcessingException {
    Finished alone = new Finished("cancelled", "Cancelado");

    assertEquals(new InterpreterEffect.Finished(CLOSED),
        effectOf(alone));
    assertFalse(JSON.writeValueAsString(alone).contains("termination"));
    assertEquals(alone, throughTheHistory(alone));
  }

  @Test
  void theTerminatedRunHasNoSubprocess() throws JsonProcessingException {
    ScopeTerminated whole = new ScopeTerminated("x", "Encerrar tudo", null,
        null, 3, 2, 1, 4);

    assertEquals(
        new InterpreterEffect.ScopeTerminated(END,
            new TerminatedScope(Optional.empty(), 3, 2, 1, 4)),
        effectOf(whole));
    assertFalse(JSON.writeValueAsString(whole).contains("scopeName"));
    assertEquals(whole, throughTheHistory(whole));
  }

  @Test
  void theTerminatedSubprocessGoesWithItsAddressAndName()
      throws JsonProcessingException {
    ScopeTerminated inner = new ScopeTerminated("sp/x", "Encerrar", "sp",
        "Conferência", 1, 0, 0, 0);

    assertEquals(
        new InterpreterEffect.ScopeTerminated(
            new Termination("sp/x", "Encerrar"),
            new TerminatedScope(
                Optional.of(
                    new TerminatedScope.Subprocess("sp", "Conferência")),
                1, 0, 0, 0)),
        effectOf(inner));
    assertEquals(inner, throughTheHistory(inner));
  }

  @Test
  void theDecisionOfTheClockCarriesItsInstants()
      throws JsonProcessingException {
    DecisionTaken fired = new DecisionTaken("token-1", "wt", "Esperar",
        List.of(), new FiringView(DUE_AT, DUE_AT, FIRED_AT));

    assertEquals(
        new InterpreterEffect.DecisionTaken(
            Optional.of(new ActivationId("token-1")), "wt", "Esperar",
            List.of(),
            Optional.of(new TimerFiring(Instant.parse(DUE_AT),
                Instant.parse(DUE_AT), Instant.parse(FIRED_AT)))),
        effectOf(fired));
    assertEquals(fired, throughTheHistory(fired));
  }

  @Test
  void theDecisionOfAPersonIsWrittenAsBefore() throws JsonProcessingException {
    DecisionTaken decided = new DecisionTaken("token-1", "a", "Aprovar",
        List.of("out"));

    assertFalse(JSON.writeValueAsString(decided).contains("firing"));
    assertEquals(
        new InterpreterEffect.DecisionTaken(
            Optional.of(new ActivationId("token-1")), "a", "Aprovar",
            List.of("out")),
        effectOf(decided));
  }
}
