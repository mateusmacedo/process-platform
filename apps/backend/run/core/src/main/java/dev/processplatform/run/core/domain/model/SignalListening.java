package dev.processplatform.run.core.domain.model;

import java.util.List;
import java.util.Set;

/**
 * Os sinais que a execução escuta: o que vale agora ({@code current}) e o que
 * estava gravado quando ela foi lida ({@code stored}), para a gravação criar e
 * apagar só as inscrições que mudaram.
 *
 * <p>
 * NOTE: a espera de uma etapa e as bordas dela que escutam o mesmo sinal
 * dividem uma inscrição só, e a diferença ({@link #added}, {@link #released})
 * é de inscrições.
 */
public record SignalListening(List<SignalListener> current,
    List<SignalListener> stored) {

  public SignalListening {
    current = current.stream().distinct().toList();
    stored = List.copyOf(stored);
  }

  public static SignalListening none() {
    return new SignalListening(List.of(), List.of());
  }

  /** A escuta como foi lida da gravação. */
  public static SignalListening of(List<SignalListener> stored) {
    return new SignalListening(stored, stored);
  }

  public SignalListening to(List<SignalListener> next) {
    return new SignalListening(next, stored);
  }

  /** Quem escuta mudou, ainda que as inscrições sejam as mesmas. */
  public boolean changed() {
    return !Set.copyOf(current).equals(Set.copyOf(stored));
  }

  public List<SignalSubscription> added() {
    return subscriptionsOnlyIn(current, stored);
  }

  public List<SignalSubscription> released() {
    return subscriptionsOnlyIn(stored, current);
  }

  private static List<SignalSubscription> subscriptionsOnlyIn(
      List<SignalListener> listeners, List<SignalListener> others) {
    List<SignalSubscription> known = subscriptionsOf(others);
    return subscriptionsOf(listeners).stream()
        .filter(one -> !known.contains(one)).toList();
  }

  private static List<SignalSubscription> subscriptionsOf(
      List<SignalListener> listeners) {
    return listeners.stream().map(SignalListener::subscription).distinct()
        .toList();
  }
}
