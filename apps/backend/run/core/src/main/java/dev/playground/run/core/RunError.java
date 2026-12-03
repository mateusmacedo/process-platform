package dev.playground.run.core;

import java.util.Objects;

/**
 * NOTE: o código é estável e é o que o entrypoint traduz para a fronteira; a
 * mensagem é segura para exibir a quem chama.
 */
public final class RunError extends RuntimeException {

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

  private RunError(Code code, String message) {
    super(message);
    this.code = Objects.requireNonNull(code, "code");
  }

  public static RunError invalidInput(String message) {
    return new RunError(Code.INVALID_INPUT, message);
  }

  public static RunError forbidden(String message) {
    return new RunError(Code.FORBIDDEN, message);
  }

  public static RunError notFound(String message) {
    return new RunError(Code.NOT_FOUND, message);
  }

  public static RunError conflict(String message) {
    return new RunError(Code.CONFLICT, message);
  }

  public Code code() {
    return code;
  }
}
