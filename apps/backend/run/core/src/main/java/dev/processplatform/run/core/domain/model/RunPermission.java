package dev.processplatform.run.core.domain.model;

import java.util.Optional;

/** Permissões do catálogo do {@code access} que valem para execuções. */
public enum RunPermission {
  READ("executions:read"),
  MANAGE("executions:manage"),
  MIGRATE("executions:migrate"),
  OVERRIDE_CHECK("executions:override-check");

  private final String value;

  RunPermission(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  /** A permissão de execuções com esse nome; vazia para as de outros. */
  public static Optional<RunPermission> of(String value) {
    for (RunPermission permission : values()) {
      if (permission.value.equals(value)) {
        return Optional.of(permission);
      }
    }
    return Optional.empty();
  }
}
