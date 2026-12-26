package dev.processplatform.board.core.domain.model;

import java.util.Objects;

/**
 * Decide se uma automação pode reagir a um evento, antes de a condição ser
 * avaliada (ADR 0047, P37).
 *
 * <p>
 * WHY: a profundidade é a do evento de origem. Um efeito de automação sai com
 * a profundidade do evento mais um, então uma reação só roda quando o evento
 * ainda está abaixo do máximo, e o efeito nunca passa de {@link #MAX_DEPTH}.
 */
public final class ChainGuard {

  public static final int MAX_DEPTH = 5;

  public enum Verdict {
    RUN,
    SELF_TRIGGERED,
    CHAIN_LIMIT
  }

  private ChainGuard() {
  }

  /**
   * Se o pedido que chega com essa profundidade já passou do máximo: vale
   * para o processo que outro dispara por sinal ou mensagem.
   */
  public static boolean isBeyondLimit(int depth) {
    return depth > MAX_DEPTH;
  }

  /**
   * {@code eventAutomationId} é o da automação que produziu o evento, ou
   * {@code null} quando a ação foi de uma pessoa ou de integração.
   */
  public static Verdict check(AutomationId automation, int eventDepth,
      String eventAutomationId) {
    Objects.requireNonNull(automation, "automation");
    if (automation.value().equals(eventAutomationId)) {
      return Verdict.SELF_TRIGGERED;
    }
    if (eventDepth >= MAX_DEPTH) {
      return Verdict.CHAIN_LIMIT;
    }
    return Verdict.RUN;
  }
}
