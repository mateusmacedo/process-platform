package dev.processplatform.board.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * NOTE: o código é estável e é o que o entrypoint traduz para a fronteira; a
 * mensagem é segura para exibir a quem chama, e {@code details} leva os dados
 * que a recusa precisa mostrar (vazio na maioria dos erros). {@code fields}
 * lista os campos recusados do esquema fora do recorte ({@code invalid_input}),
 * dos valores que não servem ao tipo do cartão ({@code invalid_card_fields})
 * e do vínculo que não pode ser ativado ({@code binding_invalid}); nos outros
 * erros, fica vazio.
 */
public final class BoardError extends RuntimeException {

  public enum Code {
    INVALID_INPUT("invalid_input"),
    FORBIDDEN("forbidden"),
    WORKSPACE_DELETED("forbidden"),
    NOT_FOUND("not_found"),
    CONFLICT("conflict"),
    PRECONDITION_FAILED("precondition_failed"),
    COLUMN_WIP_LIMIT("column_wip_limit"),
    COLUMN_LOCKED("column_locked"),
    COLUMN_HAS_CARDS("column_has_cards"),
    COLUMN_WIP_BELOW_OCCUPANCY("column_wip_below_occupancy"),
    BOARD_HAS_CARDS("board_has_cards"),
    IDEMPOTENCY_KEY_REUSED("idempotency_key_reused"),
    INVALID_CARD_FIELDS("invalid_card_fields"),
    CARD_TYPE_IN_USE("card_type_in_use"),
    ATTACHMENT_TOO_LARGE("attachment_too_large"),
    CARD_BLOCKED("card_blocked"),
    BINDING_INVALID("binding_invalid"),
    CARD_HAS_ACTIVE_RUN("card_has_active_run"),
    PROCESS_UNAVAILABLE("process_unavailable"),
    CARD_GUARDED_COLUMN("card_guarded_column"),
    COLUMN_IN_USE("column_in_use"),
    TASK_CLOSED("task_closed"),
    TASK_DELEGATED("task_delegated"),
    RUN_PAUSED("run_paused"),
    TASK_UNAVAILABLE("task_unavailable"),
    CAPACITY_WAIT_NOT_EXPIRED("capacity_wait_not_expired"),
    CHANGES_CURSOR_EXPIRED("changes_cursor_expired"),
    AUTOMATION_INVALID("automation_invalid");

    private final String value;

    Code(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  /** Um campo recusado: o nome dele e o motivo, seguro para exibir. */
  public record FieldRefusal(String name, String message) {
    public FieldRefusal {
      Objects.requireNonNull(name, "name");
      Objects.requireNonNull(message, "message");
    }
  }

  private static final String ALLOWED_ACTIONS = "allowedActions";

  private final Code code;

  /**
   * WHY: o erro nunca é serializado, porque o entrypoint o traduz na resposta
   * dentro do processo; {@code transient}, aqui e em {@code fields}, cumpre o
   * {@code Serializable} herdado de {@code Throwable} sem exigir tipos
   * serializáveis.
   */
  private final transient Map<String, Object> details;
  private final transient List<FieldRefusal> fields;

  private BoardError(Code code, String message, Map<String, Object> details,
      List<FieldRefusal> fields) {
    super(message);
    this.code = Objects.requireNonNull(code, "code");
    this.details = Map.copyOf(details);
    this.fields = List.copyOf(fields);
  }

  private BoardError(Code code, String message) {
    this(code, message, Map.of(), List.of());
  }

  public static BoardError invalidInput(String message) {
    return new BoardError(Code.INVALID_INPUT, message);
  }

  public static BoardError invalidInput(String message,
      List<FieldRefusal> fields) {
    return new BoardError(Code.INVALID_INPUT, message, Map.of(), fields);
  }

  /**
   * WHY: a resposta é a da falta de permissão, que quem pede já recebe de um
   * workspace excluído; o código interno separa o motivo no log e na medida.
   */
  public static BoardError workspaceDeleted() {
    return new BoardError(Code.WORKSPACE_DELETED,
        "Você não tem permissão para fazer isso neste espaço de trabalho");
  }

  public static BoardError forbidden(String message) {
    return new BoardError(Code.FORBIDDEN, message);
  }

  public static BoardError notFound(String message) {
    return new BoardError(Code.NOT_FOUND, message);
  }

  public static BoardError conflict(String message) {
    return new BoardError(Code.CONFLICT, message);
  }

  public static BoardError preconditionFailed(String message) {
    return new BoardError(Code.PRECONDITION_FAILED, message);
  }

  public static BoardError columnWipLimit(String message, String columnId,
      int occupancy, int limit) {
    Map<String, Object> details = Map.of("columnId", columnId, "occupancy",
        occupancy, "limit", limit);
    return new BoardError(Code.COLUMN_WIP_LIMIT, message, details, List.of());
  }

  public static BoardError columnLocked(String message) {
    return new BoardError(Code.COLUMN_LOCKED, message);
  }

  public static BoardError columnHasCards(String message) {
    return new BoardError(Code.COLUMN_HAS_CARDS, message);
  }

  public static BoardError columnWipBelowOccupancy(String message) {
    return new BoardError(Code.COLUMN_WIP_BELOW_OCCUPANCY, message);
  }

  public static BoardError boardHasCards(String message) {
    return new BoardError(Code.BOARD_HAS_CARDS, message);
  }

  public static BoardError idempotencyKeyReused(String message) {
    return new BoardError(Code.IDEMPOTENCY_KEY_REUSED, message);
  }

  public static BoardError invalidCardFields(String message,
      List<FieldRefusal> fields) {
    return new BoardError(Code.INVALID_CARD_FIELDS, message, Map.of(),
        fields);
  }

  public static BoardError cardTypeInUse(String message) {
    return new BoardError(Code.CARD_TYPE_IN_USE, message);
  }

  public static BoardError attachmentTooLarge(String message) {
    return new BoardError(Code.ATTACHMENT_TOO_LARGE, message);
  }

  public static BoardError cardBlocked(String message) {
    return new BoardError(Code.CARD_BLOCKED, message);
  }

  public static BoardError bindingInvalid(String message,
      List<FieldRefusal> fields) {
    return new BoardError(Code.BINDING_INVALID, message, Map.of(), fields);
  }

  public static BoardError automationInvalid(String message,
      List<FieldRefusal> fields) {
    return new BoardError(Code.AUTOMATION_INVALID, message, Map.of(), fields);
  }

  public static BoardError capacityWaitNotExpired(String message) {
    return new BoardError(Code.CAPACITY_WAIT_NOT_EXPIRED, message);
  }

  public static BoardError cardHasActiveRun(String message) {
    return new BoardError(Code.CARD_HAS_ACTIVE_RUN, message);
  }

  public static BoardError processUnavailable(String message) {
    return new BoardError(Code.PROCESS_UNAVAILABLE, message);
  }

  /**
   * Recusa o movimento ou a criação por uma pessoa numa coluna que o vínculo
   * protege, com o que ela pode fazer no lugar ({@code allowedActions}).
   */
  public static BoardError cardGuardedColumn(String message,
      List<String> allowedActions) {
    Map<String, Object> details = Map.of(ALLOWED_ACTIONS,
        List.copyOf(allowedActions));
    return new BoardError(Code.CARD_GUARDED_COLUMN, message, details,
        List.of());
  }

  public static BoardError columnInUse(String message) {
    return new BoardError(Code.COLUMN_IN_USE, message);
  }

  public static BoardError taskClosed(String message) {
    return new BoardError(Code.TASK_CLOSED, message);
  }

  public static BoardError taskDelegated(String message) {
    return new BoardError(Code.TASK_DELEGATED, message);
  }

  public static BoardError runPaused(String message) {
    return new BoardError(Code.RUN_PAUSED, message);
  }

  public static BoardError taskUnavailable(String message) {
    return new BoardError(Code.TASK_UNAVAILABLE, message);
  }

  public static BoardError changesCursorExpired(String message) {
    return new BoardError(Code.CHANGES_CURSOR_EXPIRED, message);
  }

  public Code code() {
    return code;
  }

  public Map<String, Object> details() {
    return details;
  }

  public List<FieldRefusal> fields() {
    return fields;
  }

  /** As ações que a recusa de coluna protegida oferece; vazia nas outras. */
  public List<String> allowedActions() {
    Object actions = details.get(ALLOWED_ACTIONS);
    if (actions instanceof List<?> listed) {
      List<String> names = new ArrayList<>();
      for (Object action : listed) {
        names.add(action.toString());
      }
      return List.copyOf(names);
    }
    return List.of();
  }
}
