package dev.processplatform.run.core.domain.model;

import java.util.Objects;

/**
 * Uma entrega que a execução já aplicou e tirou da memória do motor (ADR 0029),
 * pelo tipo e pelo id dela. {@code verdict} é a resposta que a mensagem teve,
 * para a repetição receber a mesma, e falta nos outros tipos.
 */
public record AppliedDelivery(Kind kind, String id,
    MessageVerdict.Accepted verdict) {

  /** O tipo da entrega; cada um tem os próprios ids. */
  public enum Kind {
    MILESTONE_ANSWER,
    CAPACITY_EXPIRY,
    SIGNAL_BROADCAST,
    REQUEST,
    MESSAGE
  }

  public AppliedDelivery {
    Objects.requireNonNull(kind, "kind");
    Texts.require(id, "o identificador da entrega");
  }
}
