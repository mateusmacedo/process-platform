package dev.processplatform.idempotency;

/** A recusa da chave, que cada serviço traduz para a própria fronteira. */
public final class IdempotencyRefusal extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public enum Code {
    INVALID_KEY,
    KEY_REUSED
  }

  private final Code code;

  public IdempotencyRefusal(Code code, String message) {
    super(message);
    this.code = code;
  }

  public Code code() {
    return code;
  }
}
