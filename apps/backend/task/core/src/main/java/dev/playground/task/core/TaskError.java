package dev.playground.task.core;

import java.util.Objects;

/**
 * NOTE: o código é estável e é o que o entrypoint traduz para a fronteira; a
 * mensagem é segura para exibir a quem chama.
 */
public final class TaskError extends RuntimeException {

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

  private TaskError(Code code, String message) {
    super(message);
    this.code = Objects.requireNonNull(code, "code");
  }

  public static TaskError invalidInput(String message) {
    return new TaskError(Code.INVALID_INPUT, message);
  }

  public static TaskError forbidden(String message) {
    return new TaskError(Code.FORBIDDEN, message);
  }

  public static TaskError notFound(String message) {
    return new TaskError(Code.NOT_FOUND, message);
  }

  public static TaskError conflict(String message) {
    return new TaskError(Code.CONFLICT, message);
  }

  public Code code() {
    return code;
  }
}
