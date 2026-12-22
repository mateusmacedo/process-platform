package dev.processplatform.board.core.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * O registro de uma automação reagir a um evento: a origem, a profundidade, o
 * resultado do gatilho, a condição e o resultado de cada ação, na ordem
 * (ADR 0047). Falha de ação ou de condição fica aqui como resultado, e não
 * como exceção.
 */
public record AutomationExecution(AutomationId automation, String eventId,
    String eventType, int depth, Instant at, Status status,
    Optional<String> reason, Optional<String> detail,
    List<ActionResult> actions) {

  /** Motivo de um registro sem ações executadas. */
  public static final String CHAIN_LIMIT = "automation_chain_limit";
  public static final String SELF_TRIGGERED = "automation_self_trigger";
  public static final String CONDITION_FALSE = "condition_false";
  public static final String CONDITION_FAILED = "condition_failed";

  public enum Status {
    /** As ações rodaram, cada uma com o seu resultado. */
    RAN,
    /** Não rodou: o motivo diz por quê (corte de laço, condição falsa). */
    SKIPPED,
    /** A condição não pôde ser calculada; nenhuma ação rodou. */
    FAILED
  }

  public enum ActionOutcome {
    APPLIED,
    IGNORED,
    /** O cartão já tem execução ativa: a ação não tenta de novo. */
    SKIPPED,
    FAILED
  }

  /** O resultado de uma ação: o tipo, o desfecho e o motivo, quando houver. */
  public record ActionResult(int position, String kind, ActionOutcome outcome,
      Optional<String> reason) {
    public ActionResult {
      Objects.requireNonNull(kind, "kind");
      Objects.requireNonNull(outcome, "outcome");
      Objects.requireNonNull(reason, "reason");
    }
  }

  public AutomationExecution {
    Objects.requireNonNull(automation, "automation");
    Objects.requireNonNull(eventId, "eventId");
    Objects.requireNonNull(eventType, "eventType");
    Objects.requireNonNull(at, "at");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(detail, "detail");
    actions = List.copyOf(actions);
  }

  public static AutomationExecution skipped(AutomationId automation,
      String eventId, String eventType, int depth, Instant at, String reason) {
    return new AutomationExecution(automation, eventId, eventType, depth, at,
        Status.SKIPPED, Optional.of(reason), Optional.empty(), List.of());
  }

  /** A condição não pôde ser calculada: {@code detail} traz o motivo seguro. */
  public static AutomationExecution failed(AutomationId automation,
      String eventId, String eventType, int depth, Instant at, String reason,
      String detail) {
    return new AutomationExecution(automation, eventId, eventType, depth, at,
        Status.FAILED, Optional.of(reason), Optional.of(detail), List.of());
  }

  public static AutomationExecution ran(AutomationId automation,
      String eventId, String eventType, int depth, Instant at,
      List<ActionResult> actions) {
    return new AutomationExecution(automation, eventId, eventType, depth, at,
        Status.RAN, Optional.empty(), Optional.empty(), actions);
  }
}
