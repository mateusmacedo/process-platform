package dev.processplatform.run.core.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * O Início que uma mensagem fez ocorrer: agora ({@code firing}) ou numa entrega
 * anterior dela ({@code earlier}), que não o faz ocorrer de novo.
 */
public record MessageStart(Optional<StartFiring> firing,
    Optional<RecordedStart> earlier) {

  public MessageStart {
    Objects.requireNonNull(firing, "firing");
    Objects.requireNonNull(earlier, "earlier");
  }

  public static MessageStart now(StartFiring firing) {
    return new MessageStart(Optional.of(firing), Optional.empty());
  }

  public static MessageStart before(RecordedStart earlier) {
    return new MessageStart(Optional.empty(), Optional.of(earlier));
  }

  /** A execução que a mensagem abriu, se abriu alguma. */
  public Optional<RunId> run() {
    return earlier.map(RecordedStart::run)
        .or(() -> firing.flatMap(StartFiring::run));
  }
}
