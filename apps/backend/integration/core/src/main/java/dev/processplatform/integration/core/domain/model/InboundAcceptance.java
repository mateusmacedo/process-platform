package dev.processplatform.integration.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * O recibo de uma mensagem aceita: o id dela e o instante da aceitação. A
 * repetição com a mesma chave devolve este mesmo recibo.
 */
public record InboundAcceptance(String messageId, Instant receivedAt) {

  public InboundAcceptance {
    Objects.requireNonNull(messageId, "messageId");
    Objects.requireNonNull(receivedAt, "receivedAt");
  }
}
