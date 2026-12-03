package dev.playground.board.core;

import java.util.Objects;

/**
 * NOTE: o código é estável e é o que o entrypoint traduz para a fronteira; a
 * mensagem é segura para exibir a quem chama.
 */
public final class BoardError extends RuntimeException {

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

  private BoardError(Code code, String message) {
    super(message);
    this.code = Objects.requireNonNull(code, "code");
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

  public Code code() {
    return code;
  }
}
