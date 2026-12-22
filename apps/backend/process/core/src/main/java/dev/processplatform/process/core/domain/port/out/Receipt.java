package dev.processplatform.process.core.domain.port.out;

import java.util.Objects;

/**
 * O recibo de um comando: o resumo do pedido que o gravou e o que ele
 * devolveu, para a repetição da mesma chave responder igual (ADR 0032).
 */
public record Receipt(String requestHash, Object result) {

  public Receipt {
    Objects.requireNonNull(requestHash, "requestHash");
    Objects.requireNonNull(result, "result");
  }

  public boolean answers(String hash) {
    return requestHash.equals(hash);
  }

  public <T> T result(Class<T> type) {
    return type.cast(result);
  }
}
