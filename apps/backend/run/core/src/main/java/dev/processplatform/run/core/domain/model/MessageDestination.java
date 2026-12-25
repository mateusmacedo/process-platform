package dev.processplatform.run.core.domain.model;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * As esperas escolhidas para uma mensagem entregue pelo nome: as que ainda
 * faltam ({@code pending}) e as que já a receberam ({@code received}).
 */
public record MessageDestination(List<MessageTarget> pending,
    List<MessageTarget> received) {

  public MessageDestination {
    pending = List.copyOf(pending);
    received = List.copyOf(received);
  }

  /** A mensagem sem destino: ninguém foi escolhido. */
  public static MessageDestination none() {
    return new MessageDestination(List.of(), List.of());
  }

  /** O destino recém-escolhido, em que ninguém recebeu ainda. */
  public static MessageDestination to(List<MessageTarget> chosen) {
    return new MessageDestination(chosen, List.of());
  }

  /**
   * O destino depois das respostas: quem recebeu fica marcado, e quem recusou
   * deixa de faltar.
   *
   * <p>
   * NOTE: quem já a recebeu não sai pela recusa de uma repetição.
   */
  public MessageDestination answered(Collection<MessageTarget> accepted,
      Collection<MessageTarget> refused) {
    Set<MessageTarget> reached = new LinkedHashSet<>(received);
    reached.addAll(accepted);
    List<MessageTarget> left = pending.stream()
        .filter(target -> !reached.contains(target)
            && !refused.contains(target))
        .toList();
    return new MessageDestination(left, List.copyOf(reached));
  }

  public boolean includes(MessageTarget target) {
    return pending.contains(target) || received.contains(target);
  }

  /** Ninguém a recebeu e ninguém falta: outra espera pode ficar com ela. */
  public boolean isFree() {
    return pending.isEmpty() && received.isEmpty();
  }

  /** Todas as escolhidas já a receberam. */
  public boolean isComplete() {
    return pending.isEmpty() && !received.isEmpty();
  }
}
