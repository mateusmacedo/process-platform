package dev.processplatform.run.core;

import java.util.Objects;

/**
 * NOTE: o código é estável e é o que o entrypoint traduz para a fronteira; a
 * mensagem é segura para exibir a quem chama. {@code conflict} é a gravação
 * recusada porque a execução mudou desde a leitura; os pedidos que o estado
 * da execução não comporta têm código próprio ({@code run_closed},
 * {@code run_paused}, {@code run_not_paused}, no sinal para uma etapa que
 * não o espera, {@code activation_not_waiting}, e, no incidente que já não
 * está aberto, {@code incident_resolved}), a resolução que o incidente não
 * aceita, {@code resolution_not_allowed}, a pausa e a retomada pedidas numa
 * execução filha, {@code run_is_child}, a chave de idempotência usada
 * antes num pedido diferente, {@code idempotency_key_reused}, e o cursor do
 * registro de mudanças mais velho que a retenção,
 * {@code changes_cursor_expired}.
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
    ACTIVATION_NOT_WAITING("activation_not_waiting"),
    INCIDENT_RESOLVED("incident_resolved"),
    RESOLUTION_NOT_ALLOWED("resolution_not_allowed"),
    RUN_IS_CHILD("run_is_child"),
    IDEMPOTENCY_KEY_REUSED("idempotency_key_reused"),
    CHANGES_CURSOR_EXPIRED("changes_cursor_expired"),
    MIGRATION_IN_PROGRESS("migration_in_progress"),
    RUN_NOT_MIGRATABLE("run_not_migratable"),
    PRECONDITION_FAILED("precondition_failed"),
    PRECONDITION_REQUIRED("precondition_required"),
    WORKSPACE_DELETED("forbidden");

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

  /**
   * WHY: o código interno separa a recusa no log e na medida; o valor que sai é
   * o de uma recusa comum.
   */
  public static RunError workspaceDeleted() {
    return new RunError(Code.WORKSPACE_DELETED, "O workspace foi excluído.");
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

  public static RunError activationNotWaiting(String message) {
    return new RunError(Code.ACTIVATION_NOT_WAITING, message);
  }

  public static RunError incidentResolved(String message) {
    return new RunError(Code.INCIDENT_RESOLVED, message);
  }

  public static RunError resolutionNotAllowed(String message) {
    return new RunError(Code.RESOLUTION_NOT_ALLOWED, message);
  }

  public static RunError runIsChild(String message) {
    return new RunError(Code.RUN_IS_CHILD, message);
  }

  public static RunError idempotencyKeyReused(String message) {
    return new RunError(Code.IDEMPOTENCY_KEY_REUSED, message);
  }

  public static RunError changesCursorExpired(String message) {
    return new RunError(Code.CHANGES_CURSOR_EXPIRED, message);
  }

  public static RunError migrationInProgress(String message) {
    return new RunError(Code.MIGRATION_IN_PROGRESS, message);
  }

  public static RunError runNotMigratable(String message) {
    return new RunError(Code.RUN_NOT_MIGRATABLE, message);
  }

  public static RunError preconditionFailed(String message) {
    return new RunError(Code.PRECONDITION_FAILED, message);
  }

  public static RunError preconditionRequired(String message) {
    return new RunError(Code.PRECONDITION_REQUIRED, message);
  }

  public Code code() {
    return code;
  }
}
