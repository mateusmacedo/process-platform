package dev.processplatform.process.core.domain.model;

/**
 * Erro impede o processo de fazer sentido e bloqueia a publicação; aviso
 * aponta o que falta para operá-lo.
 */
public enum Severity {
  ERROR("error"),
  WARNING("warning");

  private final String value;

  Severity(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }
}
