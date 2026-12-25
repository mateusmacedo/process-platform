package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * As mensagens que a execução espera: o que vale agora ({@code current}) e o
 * que estava gravado quando ela foi lida ({@code stored}), para a gravação
 * criar e apagar só as inscrições que mudaram.
 *
 * <p>
 * NOTE: a espera de uma etapa e a borda dela à espera da mesma mensagem
 * dividem uma inscrição só: a mensagem é consumida uma vez, e quem fica com
 * ela é regra do interpretador.
 */
public record MessageListening(List<MessageListener> current,
    List<MessageListener> stored) {

  public MessageListening {
    current = List.copyOf(new LinkedHashSet<>(current));
    stored = List.copyOf(stored);
  }

  public static MessageListening none() {
    return new MessageListening(List.of(), List.of());
  }

  /** A escuta como foi lida da gravação. */
  public static MessageListening of(List<MessageListener> stored) {
    return new MessageListening(stored, stored);
  }

  /**
   * As esperas depois de um passo; a que já existia guarda o instante da
   * última mensagem que a API registrou para ela.
   */
  public MessageListening to(List<MessageListener> next) {
    List<MessageListener> kept = new ArrayList<>();
    for (MessageListener listener : next) {
      kept.add(current.stream().filter(listener::sameWaitAs).findFirst()
          .map(listener::continuing).orElse(listener));
    }
    return new MessageListening(kept, stored);
  }

  /** A API registrou uma mensagem para a ativação no instante dado. */
  MessageListening requested(ActivationId activation, String messageName,
      Instant at) {
    List<MessageListener> marked = new ArrayList<>();
    for (MessageListener listener : current) {
      boolean addressed = listener.subscription().serves(activation,
          messageName);
      marked.add(addressed ? listener.requested(at) : listener);
    }
    return new MessageListening(marked, stored);
  }

  /** A espera da ativação por essa mensagem, vazia quando ela não a espera. */
  public Optional<MessageListener> find(ActivationId activation,
      String messageName) {
    return current.stream().filter(listener -> listener.subscription()
        .serves(activation, messageName)).findFirst();
  }

  /** Quem espera mudou, ainda que as inscrições sejam as mesmas. */
  public boolean changed() {
    return !Set.copyOf(current).equals(Set.copyOf(stored));
  }

  /**
   * As inscrições que a gravação cria ou regrava: a espera nova e a que passou
   * a exigir outro valor de uma chave de correlação.
   */
  public Set<MessageSubscription> added() {
    Set<MessageSubscription> subscriptions = subscriptionsOf(current);
    subscriptions.removeAll(subscriptionsOf(stored));
    return subscriptions;
  }

  /**
   * As inscrições que a gravação apaga: as das esperas que acabaram.
   *
   * <p>
   * WHY: a que só mudou de chave é regravada no mesmo item, e uma transação do
   * DynamoDB não aceita duas ações no mesmo item.
   */
  public Set<MessageSubscription> released() {
    Set<MessageSubscription> kept = subscriptionsOf(current);
    Set<MessageSubscription> subscriptions = subscriptionsOf(stored);
    subscriptions.removeIf(
        known -> kept.stream().anyMatch(known::isSameWaitAs));
    return subscriptions;
  }

  private static Set<MessageSubscription> subscriptionsOf(
      List<MessageListener> listeners) {
    Set<MessageSubscription> subscriptions = new LinkedHashSet<>();
    listeners.forEach(listener -> subscriptions.add(listener.subscription()));
    return subscriptions;
  }
}
