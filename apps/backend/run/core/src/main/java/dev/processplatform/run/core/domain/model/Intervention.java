package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Um pedido de cancelar, pausar ou retomar, gravado pela API e ainda não
 * cumprido pelo motor: quem pediu, o motivo, a chave do pedido e o instante.
 */
public record Intervention(Kind kind, Actor by, Optional<String> reason,
    IdempotencyKey request, Instant at) {

  public enum Kind {
    CANCEL,
    PAUSE,
    RESUME,
    MIGRATE
  }

  public Intervention {
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(by, "by");
    reason = Texts.optional(reason);
    Objects.requireNonNull(request, "request");
    Objects.requireNonNull(at, "at");
  }

  static Intervention of(Kind kind, Optional<String> reason, Authorship by) {
    return new Intervention(kind, by.actor(), reason, by.cause(), by.at());
  }
}
