package dev.processplatform.task.core;

import java.util.Objects;

/**
 * NOTE: o código é estável e é o que o entrypoint traduz para a fronteira; a
 * mensagem é segura para exibir a quem chama. {@code conflict} é a gravação
 * recusada porque a tarefa mudou desde a leitura; a decisão que a tarefa não
 * aceita tem código próprio ({@code task_closed}, {@code task_superseded},
 * {@code task_expired}, {@code run_paused}), e a chave de idempotência usada
 * antes em outro pedido também ({@code idempotency_key_reused}). Quem não
 * responde pela tarefa recebe {@code not_eligible} ao assumir e
 * {@code not_assignee} ao decidir ou devolver; a tarefa assumida por outra
 * pessoa, {@code task_already_claimed} ao assumir; a atribuição a quem não
 * participa do workspace, {@code assignee_not_member}; e o cursor do registro
 * de mudanças mais velho que a retenção, {@code changes_cursor_expired}.
 */
public final class TaskError extends RuntimeException {

  public enum Code {
    INVALID_INPUT("invalid_input"),
    FORBIDDEN("forbidden"),
    NOT_FOUND("not_found"),
    CONFLICT("conflict"),
    TASK_CLOSED("task_closed"),
    RUN_PAUSED("run_paused"),
    IDEMPOTENCY_KEY_REUSED("idempotency_key_reused"),
    NOT_ELIGIBLE("not_eligible"),
    NOT_ASSIGNEE("not_assignee"),
    TASK_ALREADY_CLAIMED("task_already_claimed"),
    TASK_EXPIRED("task_expired"),
    TASK_SUPERSEDED("task_superseded"),
    ASSIGNEE_NOT_MEMBER("assignee_not_member"),
    CHANGES_CURSOR_EXPIRED("changes_cursor_expired");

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

  public static TaskError notEligible(String message) {
    return new TaskError(Code.NOT_ELIGIBLE, message);
  }

  public static TaskError notAssignee(String message) {
    return new TaskError(Code.NOT_ASSIGNEE, message);
  }

  public static TaskError taskAlreadyClaimed(String message) {
    return new TaskError(Code.TASK_ALREADY_CLAIMED, message);
  }

  public static TaskError taskExpired(String message) {
    return new TaskError(Code.TASK_EXPIRED, message);
  }

  public static TaskError taskSuperseded(String message) {
    return new TaskError(Code.TASK_SUPERSEDED, message);
  }

  public static TaskError assigneeNotMember(String message) {
    return new TaskError(Code.ASSIGNEE_NOT_MEMBER, message);
  }

  public static TaskError changesCursorExpired(String message) {
    return new TaskError(Code.CHANGES_CURSOR_EXPIRED, message);
  }

  public Code code() {
    return code;
  }
}
