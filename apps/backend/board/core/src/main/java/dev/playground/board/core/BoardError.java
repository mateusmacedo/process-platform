package dev.playground.board.core;

import java.util.Map;
import java.util.Objects;

/**
 * NOTE: o código é estável e é o que o entrypoint traduz para a fronteira; a
 * mensagem é segura para exibir a quem chama, e {@code details} leva os dados
 * que a recusa precisa mostrar (vazio na maioria dos erros).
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
  private final Map<String, Object> details;

  private BoardError(Code code, String message, Map<String, Object> details) {
    super(message);
    this.code = Objects.requireNonNull(code, "code");
    this.details = Map.copyOf(details);
  }

  private BoardError(Code code, String message) {
    this(code, message, Map.of());
  }

  public static BoardError invalidInput(String message) {
    return new BoardError(Code.INVALID_INPUT, message);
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
    return new BoardError(Code.COLUMN_WIP_LIMIT, message, details);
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

  public Code code() {
    return code;
  }

  public Map<String, Object> details() {
    return details;
  }
}
