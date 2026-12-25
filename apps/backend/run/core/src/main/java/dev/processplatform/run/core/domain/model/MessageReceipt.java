package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * O recibo da mensagem que a API registrou: a ativação, o nome e o instante do
 * registro; o pedido repetido com a mesma chave recebe o mesmo recibo.
 */
public record MessageReceipt(ActivationId activation, String messageName,
    Instant receivedAt) {

  public MessageReceipt {
    Objects.requireNonNull(activation, "activation");
    Texts.require(messageName, "o nome da mensagem");
    Objects.requireNonNull(receivedAt, "receivedAt");
  }
}
