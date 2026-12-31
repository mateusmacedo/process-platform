package dev.processplatform.task.core;

import java.util.List;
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
    CHANGES_CURSOR_EXPIRED("changes_cursor_expired"),
    FILE_TYPE_NOT_ACCEPTED("file_type_not_accepted"),
    TOO_MANY_FILES("too_many_files"),
    FILE_TOO_LARGE("file_too_large"),
    FIELD_CHECK_REFUSED("field_check_refused"),
    FIELD_CHECK_UNAVAILABLE("field_check_unavailable"),
    TOO_MANY_CHECKS("too_many_checks"),
    TOO_MANY_CHECKED_VALUES("too_many_checked_values"),
    PRECONDITION_FAILED("precondition_failed"),
    PRECONDITION_REQUIRED("precondition_required");

    private final String value;

    Code(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  /**
   * O que foi recusado, com o texto que a tela mostra junto dele: um campo do
   * formulário ou, na atribuição, uma pessoa, pelo ID.
   */
  public record Field(String name, String message) {
  }

  private final Code code;
  private final transient List<Field> fields;

  private TaskError(Code code, String message) {
    this(code, message, List.of());
  }

  private TaskError(Code code, String message, List<Field> fields) {
    super(message);
    this.code = Objects.requireNonNull(code, "code");
    this.fields = List.copyOf(fields);
  }

  /** Os campos recusados, na ordem do formulário; nunca vazia. */
  public static TaskError fieldCheckRefused(List<Field> fields) {
    return new TaskError(Code.FIELD_CHECK_REFUSED, fields.get(0).message(),
        fields);
  }

  /** Os campos que exigem resposta e não a tiveram; nunca vazia. */
  public static TaskError fieldCheckUnavailable(List<Field> fields) {
    return new TaskError(Code.FIELD_CHECK_UNAVAILABLE,
        fields.get(0).message(), fields);
  }

  public static TaskError tooManyChecks(String message) {
    return new TaskError(Code.TOO_MANY_CHECKS, message);
  }

  public static TaskError tooManyCheckedValues(String message) {
    return new TaskError(Code.TOO_MANY_CHECKED_VALUES, message);
  }

  public static TaskError invalidInput(String message, List<Field> fields) {
    return new TaskError(Code.INVALID_INPUT, message, fields);
  }

  public List<Field> fields() {
    return fields;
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

  public static TaskError preconditionFailed(String message) {
    return new TaskError(Code.PRECONDITION_FAILED, message);
  }

  public static TaskError preconditionRequired(String message) {
    return new TaskError(Code.PRECONDITION_REQUIRED, message);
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

  /** As pessoas que não participam, pelo ID delas; nunca vazia. */
  public static TaskError assigneeNotMember(String message,
      List<Field> people) {
    return new TaskError(Code.ASSIGNEE_NOT_MEMBER, message, people);
  }

  public static TaskError changesCursorExpired(String message) {
    return new TaskError(Code.CHANGES_CURSOR_EXPIRED, message);
  }

  public static TaskError fileTypeNotAccepted(String message) {
    return new TaskError(Code.FILE_TYPE_NOT_ACCEPTED, message);
  }

  public static TaskError tooManyFiles(String message) {
    return new TaskError(Code.TOO_MANY_FILES, message);
  }

  public static TaskError fileTooLarge(String message) {
    return new TaskError(Code.FILE_TOO_LARGE, message);
  }

  public Code code() {
    return code;
  }
}
