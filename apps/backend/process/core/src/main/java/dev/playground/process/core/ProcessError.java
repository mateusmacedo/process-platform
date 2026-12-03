package dev.playground.process.core;

import java.util.Objects;

/**
 * NOTE: o código é estável e é o que o entrypoint traduz para a fronteira; a
 * mensagem é segura para exibir a quem chama.
 */
public final class ProcessError extends RuntimeException {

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

  private ProcessError(Code code, String message) {
    super(message);
    this.code = Objects.requireNonNull(code, "code");
  }

  public static ProcessError invalidInput(String message) {
    return new ProcessError(Code.INVALID_INPUT, message);
  }

  public static ProcessError forbidden(String message) {
    return new ProcessError(Code.FORBIDDEN, message);
  }

  public static ProcessError notFound(String message) {
    return new ProcessError(Code.NOT_FOUND, message);
  }

  public static ProcessError conflict(String message) {
    return new ProcessError(Code.CONFLICT, message);
  }

  public Code code() {
    return code;
  }
}
