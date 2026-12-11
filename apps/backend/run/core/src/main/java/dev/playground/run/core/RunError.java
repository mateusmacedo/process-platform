package dev.playground.run.core;

import java.util.Objects;

/**
 * NOTE: o código é estável e é o que o entrypoint traduz para a fronteira; a
 * mensagem é segura para exibir a quem chama. {@code conflict} é a gravação
 * recusada porque a execução mudou desde a leitura; os pedidos que o estado
 * da execução não comporta têm código próprio ({@code run_closed},
 * {@code run_paused}, {@code run_not_paused}), e a chave de idempotência
 * usada antes num pedido diferente, {@code idempotency_key_reused}.
 */
public final class RunError extends RuntimeException {

  public enum Code {
    INVALID_INPUT("invalid_input"),
    FORBIDDEN("forbidden"),
    NOT_FOUND("not_found"),
    CONFLICT("conflict"),
    RUN_CLOSED("run_closed"),
    RUN_PAUSED("run_paused"),
    RUN_NOT_PAUSED("run_not_paused"),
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

  public static RunError runClosed(String message) {
    return new RunError(Code.RUN_CLOSED, message);
  }

  public static RunError runPaused(String message) {
    return new RunError(Code.RUN_PAUSED, message);
  }

  public static RunError runNotPaused(String message) {
    return new RunError(Code.RUN_NOT_PAUSED, message);
  }

  public static RunError idempotencyKeyReused(String message) {
    return new RunError(Code.IDEMPOTENCY_KEY_REUSED, message);
  }

  public Code code() {
    return code;
  }
}
