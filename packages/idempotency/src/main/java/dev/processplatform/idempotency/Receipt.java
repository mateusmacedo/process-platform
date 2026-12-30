package dev.processplatform.idempotency;

/** O recibo guardado de um pedido que já mudou alguma coisa. */
public record Receipt(String requestHash, Object result) {

  public <T> T result(Class<T> type) {
    return type.cast(result);
  }
}
