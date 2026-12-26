package dev.processplatform.board.core.domain.model;

import java.util.Objects;

/**
 * A corrente de um comando: quantas automações já encadearam até ele, qual foi
 * a última e o evento que a acionou (ADR 0047). Um pedido de pessoa tem
 * profundidade 0 e nenhuma automação; o efeito de uma automação sai com a
 * profundidade do evento de origem mais um, e o {@code eventId} dele é a causa
 * do efeito.
 *
 * <p>
 * WHY: a invariante é a mesma do {@code OutboxEvent}: automação só com
 * profundidade. A profundidade pode vir sem automação, na cadeia de processos
 * que se iniciam por evento, e o limite a corta do mesmo jeito.
 */
public record ChainLink(int depth, String automationId, String automationName,
    String eventId) {

  public ChainLink {
    if (depth < 0) {
      throw new IllegalArgumentException(
          "A profundidade não pode ser negativa");
    }
    if (automationId != null && depth == 0) {
      throw new IllegalArgumentException(
          "A automação pede profundidade maior que 0");
    }
  }

  /** A corrente lida de uma linha do board, sem o evento de origem. */
  public ChainLink(int depth, String automationId, String automationName) {
    this(depth, automationId, automationName, null);
  }

  /** O pedido de uma pessoa, ou de integração, que não veio de automação. */
  public static ChainLink person() {
    return new ChainLink(0, null, null, null);
  }

  /** O efeito de uma automação, a partir da profundidade do evento de origem. */
  public static ChainLink effectOf(int eventDepth, AutomationId automation,
      String automationName, String eventId) {
    Objects.requireNonNull(automation, "automation");
    Objects.requireNonNull(automationName, "automationName");
    Objects.requireNonNull(eventId, "eventId");
    return new ChainLink(eventDepth + 1, automation.value(), automationName,
        eventId);
  }
}
