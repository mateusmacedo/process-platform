package dev.playground.access.core;

import java.util.Objects;

/**
 * NOTE: o código é estável e é o que o entrypoint traduz para a fronteira; a
 * mensagem é segura para exibir a quem chama.
 */
public final class AccessError extends RuntimeException {

  public enum Code {
    INVALID_INPUT("invalid_input"),
    FORBIDDEN("forbidden"),
    NOT_FOUND("not_found"),
    CONFLICT("conflict");

    private final String value;

    Code(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  private final Code code;

  private AccessError(Code code, String message) {
    super(message);
    this.code = Objects.requireNonNull(code, "code");
  }

  public static AccessError invalidInput(String message) {
    return new AccessError(Code.INVALID_INPUT, message);
  }

  public static AccessError forbidden(String message) {
    return new AccessError(Code.FORBIDDEN, message);
  }

  public static AccessError notFound(String message) {
    return new AccessError(Code.NOT_FOUND, message);
  }

  public static AccessError conflict(String message) {
    return new AccessError(Code.CONFLICT, message);
  }

  public Code code() {
    return code;
  }
}
