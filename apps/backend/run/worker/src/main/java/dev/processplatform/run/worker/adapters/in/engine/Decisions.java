package dev.processplatform.run.worker.adapters.in.engine;

import java.util.Map;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunRefusal;

/**
 * A decisão de uma tarefa como acontecimento do interpretador (ADR 0039), com
 * a ficha da ativação, para a decisão valer só enquanto a etapa espera por
 * ela; e a recusa do interpretador como motivo de recusa do update.
 */
final class Decisions {

  static final String STEP_ALREADY_RESOLVED = "step_already_resolved";
  static final String RUN_CLOSED = "run_closed";
  static final String RUN_PAUSED = "run_paused";
  static final String INVALID_DECISION = "invalid_decision";

  /**
   * As recusas que dizem que a etapa não espera mais esta decisão; as outras
   * dizem que a decisão não serve à etapa.
   */
  private static final Set<String> GONE = Set.of(
      RunRefusal.UNKNOWN_TOKEN.code(), RunRefusal.UNKNOWN_STEP.code(),
      RunRefusal.NOT_ACTIONABLE.code());

  private Decisions() {
  }

  static RunEvent eventOf(DecisionInput decision) {
    Map<String, Object> values = decision.values() == null
        ? Map.of()
        : decision.values();
    return switch (decision.action()) {
      case DecisionInput.CHOOSE -> new RunEvent.Choose(decision.step(),
          decision.activationId(), decision.exits(), values, decision.note());
      case DecisionInput.RAISE -> new RunEvent.Raise(decision.step(),
          decision.activationId(), decision.exception(), decision.note());
      case DecisionInput.COMPLETE -> new RunEvent.Complete(decision.step(),
          decision.activationId(), values, decision.note());
      default -> throw new IllegalArgumentException(
          "ação de decisão desconhecida: " + decision.action());
    };
  }

  /** O motivo da recusa do update para a recusa do interpretador. */
  static String reasonOf(RunRefusal refusal) {
    if (RunRefusal.NOT_RUNNING.code().equals(refusal.code())) {
      return RUN_CLOSED;
    }
    if (GONE.contains(refusal.code())) {
      return STEP_ALREADY_RESOLVED;
    }
    return INVALID_DECISION;
  }
}
