package dev.processplatform.inference.domain.model;

import java.util.Objects;

/**
 * O que se pode contar de uma chamada: o nome registrado da ferramenta, ou
 * {@value #UNKNOWN_TOOL}, e {@value #ANSWERED} ou o código da recusa.
 */
public record CallRecord(String tool, String outcome) {

  public static final String UNKNOWN_TOOL = "unknown";

  public static final String ANSWERED = "answered";

  public CallRecord {
    Objects.requireNonNull(tool, "tool");
    Objects.requireNonNull(outcome, "outcome");
  }
}
