package dev.playground.board.core;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * NOTE: o código é estável e é o que o entrypoint traduz para a fronteira; a
 * mensagem é segura para exibir a quem chama, e {@code details} leva os dados
 * que a recusa precisa mostrar (vazio na maioria dos erros). {@code fields}
 * lista os campos recusados do esquema fora do recorte ({@code invalid_input})
 * e dos valores que não servem ao tipo do cartão
 * ({@code invalid_card_fields}); nos outros erros, fica vazio.
 */
public final class BoardError extends RuntimeException {

  public enum Code {
    INVALID_INPUT("invalid_input"),
    FORBIDDEN("forbidden"),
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
    LEGACY_FIELD_TOO_LARGE("legacy_field_too_large");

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

  public static BoardError legacyFieldTooLarge(String message) {
    return new BoardError(Code.LEGACY_FIELD_TOO_LARGE, message);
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
}
