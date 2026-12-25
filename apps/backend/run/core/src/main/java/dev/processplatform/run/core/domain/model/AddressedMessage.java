package dev.processplatform.run.core.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Uma mensagem do processo endereçada a uma ativação que a espera. O
 * {@code messageId} é o mesmo em toda repetição da mensagem, e o
 * {@code deliveryId}, o {@code eventId} do que a trouxe, é a causa do que ela
 * mudar.
 */
public record AddressedMessage(String messageId, String deliveryId,
    String activationId, String messageName, Map<String, Object> values) {

  public AddressedMessage {
    Texts.require(messageId, "o identificador da mensagem");
    Texts.require(deliveryId, "a entrega da mensagem");
    Texts.require(activationId, "a ativação da mensagem");
    Texts.require(messageName, "o nome da mensagem");
    values = values == null
        ? Map.of()
        : Collections.unmodifiableMap(new LinkedHashMap<>(values));
  }

  /**
   * O que a execução aplica uma vez só: a mensagem nesta ativação (ADR 0032).
   */
  public String deliveryKey() {
    return messageId + "#" + activationId;
  }
}
