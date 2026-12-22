package dev.processplatform.process.core.domain.model;

import java.util.Arrays;
import java.util.Optional;

/**
 * As permissões que o {@code access} dá à pessoa em um workspace e que o
 * serviço usa, com o código que ele publica (ADR 0033): as de processos e a
 * de administrar o workspace, que cuida das conexões (ADR 0044).
 */
public enum ProcessPermission {
  READ("processes:read"),
  CREATE("processes:create"),
  UPDATE("processes:update"),
  PUBLISH("processes:publish"),
  MANAGE_WORKSPACE("workspace:manage");

  private final String value;

  ProcessPermission(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  /** A permissão do código, ou vazio para um código que o serviço não usa. */
  public static Optional<ProcessPermission> of(String code) {
    return Arrays.stream(values())
        .filter(permission -> permission.value.equals(code)).findFirst();
  }
}
