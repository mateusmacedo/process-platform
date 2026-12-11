package dev.playground.task.core;

import java.util.Objects;

/**
 * NOTE: o código é estável e é o que o entrypoint traduz para a fronteira; a
 * mensagem é segura para exibir a quem chama. {@code conflict} é a gravação
 * recusada porque a tarefa mudou desde a leitura; a decisão que a tarefa não
 * aceita tem código próprio ({@code task_closed}, {@code run_paused}), e a
 * chave de idempotência usada antes em outro pedido também
 * ({@code idempotency_key_reused}).
 */
public final class TaskError extends RuntimeException {

  public enum Code {
    INVALID_INPUT("invalid_input"),
    FORBIDDEN("forbidden"),
    NOT_FOUND("not_found"),
    CONFLICT("conflict"),
    TASK_CLOSED("task_closed"),
    RUN_PAUSED("run_paused"),
    IDEMPOTENCY_KEY_REUSED("idempotency_key_reused");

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

  public static TaskError taskClosed(String message) {
    return new TaskError(Code.TASK_CLOSED, message);
  }

  public static TaskError runPaused(String message) {
    return new TaskError(Code.RUN_PAUSED, message);
  }

  public static TaskError idempotencyKeyReused(String message) {
    return new TaskError(Code.IDEMPOTENCY_KEY_REUSED, message);
  }

  public Code code() {
    return code;
  }
}
