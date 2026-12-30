package dev.processplatform.run.core.domain.model;

import java.util.List;

/**
 * A exceção à conferência por API: a justificativa de quem a pediu e os campos,
 * pelo endereço, que passaram por causa dela.
 */
public record CheckOverride(String justification, List<String> fields) {

  public static final int MIN_JUSTIFICATION = 10;
  public static final int MAX_JUSTIFICATION = 500;

  public CheckOverride {
    Texts.require(justification, "a justificativa");
    fields = List.copyOf(fields);
  }
}
