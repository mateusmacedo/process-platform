package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * O recibo do sinal que a API registrou: a ativação, o evento e o instante
 * do registro; o pedido repetido com a mesma chave recebe o mesmo recibo.
 */
public record SignalReceipt(ActivationId activation, String eventName,
    Instant receivedAt) {

  public SignalReceipt {
    Objects.requireNonNull(activation, "activation");
    Texts.require(eventName, "o evento do sinal");
    Objects.requireNonNull(receivedAt, "receivedAt");
  }
}
