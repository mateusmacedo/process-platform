package dev.processplatform.assistance.core.domain.model;

import java.util.Objects;

/**
 * O que aconteceu num pedido de cancelamento: a sugestão para a resposta e, para
 * o log de quem a recebe, quem a cancelou.
 *
 * <p>
 * NOTE: {@code cancelledBy} é nulo quando este pedido não cancelou nada, porque
 * a sugestão já tinha um desfecho. O log leva só identificadores, e nunca a
 * {@code suggestion} inteira, que pode trazer texto.
 */
public record CancellationReport(Suggestion suggestion, PersonId cancelledBy) {

  public CancellationReport {
    Objects.requireNonNull(suggestion, "suggestion");
  }

  public static CancellationReport cancelled(Suggestion suggestion,
      PersonId cancelledBy) {
    Objects.requireNonNull(cancelledBy, "cancelledBy");
    return new CancellationReport(suggestion, cancelledBy);
  }

  public static CancellationReport unchanged(Suggestion suggestion) {
    return new CancellationReport(suggestion, null);
  }

  public boolean cancelledByAnotherPerson() {
    return cancelledBy != null && !suggestion.belongsTo(cancelledBy);
  }
}
