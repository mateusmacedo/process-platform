package dev.processplatform.integration.core.domain.model;

import java.util.Arrays;
import java.util.Optional;

/**
 * As permissões que o {@code access} dá à pessoa no workspace e que este
 * serviço
 * usa (ADR 0033). A administração de webhooks e entradas usa
 * {@code workspace:manage}, como as conexões do {@code process}.
 */
public enum IntegrationPermission {
  MANAGE_WORKSPACE("workspace:manage");

  private final String value;

  IntegrationPermission(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  public static Optional<IntegrationPermission> of(String code) {
    return Arrays.stream(values())
        .filter(permission -> permission.value.equals(code))
        .findFirst();
  }
}
