package dev.processplatform.process.core.domain.model;

import java.util.Arrays;
import java.util.Optional;

/**
 * O que o parceiro é na colaboração, como no BPMN: a empresa
 * ({@code PartnerEntity}) ou o papel que uma empresa cumpre
 * ({@code PartnerRole}).
 */
public enum PartnerType {
  ENTITY("entity"),
  ROLE("role");

  private final String value;

  PartnerType(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  /** O tipo do código, ou vazio para um código desconhecido. */
  public static Optional<PartnerType> of(String code) {
    return Arrays.stream(values()).filter(type -> type.value.equals(code))
        .findFirst();
  }
}
