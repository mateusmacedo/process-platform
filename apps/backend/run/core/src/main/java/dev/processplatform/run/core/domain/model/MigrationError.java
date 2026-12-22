package dev.processplatform.run.core.domain.model;

import java.util.Objects;

/**
 * NOTE: o código é estável e o entrypoint o traduz para a fronteira; a
 * mensagem é segura para exibir a quem chama. Erros de plano e de análise
 * desta fase; o mapeamento para HTTP (412, 428, 409) é do passo 11.10.
 */
public final class MigrationError extends RuntimeException {

  public enum Code {
    INVALID_INPUT("invalid_input"),
    PLAN_INVALID("migration_plan_invalid"),
    PLAN_STALE("migration_plan_stale"),
    TARGET_NOT_RESUMABLE("migration_target_not_resumable"),
    ANALYSIS_STALE("migration_analysis_stale"),
    TRANSITION_REFUSED("migration_transition_refused"),
    BATCH_LIMIT("migration_batch_limit");

    private final String value;

    Code(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  private final Code code;

  private MigrationError(Code code, String message) {
    super(message);
    this.code = Objects.requireNonNull(code, "code");
  }

  public static MigrationError invalidInput(String message) {
    return new MigrationError(Code.INVALID_INPUT, message);
  }

  public static MigrationError planInvalid(String message) {
    return new MigrationError(Code.PLAN_INVALID, message);
  }

  public static MigrationError planStale(String message) {
    return new MigrationError(Code.PLAN_STALE, message);
  }

  public static MigrationError targetNotResumable(String message) {
    return new MigrationError(Code.TARGET_NOT_RESUMABLE, message);
  }

  public static MigrationError analysisStale(String message) {
    return new MigrationError(Code.ANALYSIS_STALE, message);
  }

  public static MigrationError transitionRefused(String message) {
    return new MigrationError(Code.TRANSITION_REFUSED, message);
  }

  public static MigrationError batchLimit(String message) {
    return new MigrationError(Code.BATCH_LIMIT, message);
  }

  public Code code() {
    return code;
  }
}
