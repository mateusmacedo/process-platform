package dev.processplatform.assistance.core.domain.model;

import java.util.Arrays;
import java.util.Optional;

/**
 * As permissões que o {@code access} dá à pessoa no workspace e que este
 * serviço usa (ADR 0033). A assistência propõe só o que a pessoa já poderia
 * fazer à mão; as próprias dela alcançam apenas as sugestões de outras
 * pessoas.
 */
public enum AssistancePermission {
  MANAGE_WORKSPACE("workspace:manage"),
  READ_PROCESSES("processes:read"),
  CREATE_PROCESSES("processes:create"),
  UPDATE_PROCESSES("processes:update"),
  READ_SUGGESTIONS("suggestions:read"),
  MANAGE_SUGGESTIONS("suggestions:manage"),
  READ_BOARDS("boards:read"),
  READ_EXECUTIONS("executions:read"),
  READ_TASKS("tasks:read"),
  COMPLETE_TASKS("tasks:complete");

  private final String value;

  AssistancePermission(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  public static Optional<AssistancePermission> of(String code) {
    return Arrays.stream(values())
        .filter(permission -> permission.value.equals(code)).findFirst();
  }
}
