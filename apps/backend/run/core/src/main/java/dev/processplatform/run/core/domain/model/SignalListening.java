package dev.processplatform.run.core.domain.model;

import java.util.List;

/**
 * Os sinais que a execução escuta: o que vale agora ({@code current}) e o que
 * estava gravado quando ela foi lida ({@code stored}), para a gravação criar e
 * apagar só as inscrições que mudaram.
 */
public record SignalListening(List<SignalSubscription> current,
    List<SignalSubscription> stored) {

  public SignalListening {
    current = current.stream().distinct().toList();
    stored = List.copyOf(stored);
  }

  public static SignalListening none() {
    return new SignalListening(List.of(), List.of());
  }

  /** A escuta como foi lida da gravação. */
  public static SignalListening of(List<SignalSubscription> stored) {
    return new SignalListening(stored, stored);
  }

  public SignalListening to(List<SignalSubscription> next) {
    return new SignalListening(next, stored);
  }

  public boolean changed() {
    return !added().isEmpty() || !released().isEmpty();
  }

  public List<SignalSubscription> added() {
    return current.stream().filter(one -> !stored.contains(one)).toList();
  }

  public List<SignalSubscription> released() {
    return stored.stream().filter(one -> !current.contains(one)).toList();
  }
}
