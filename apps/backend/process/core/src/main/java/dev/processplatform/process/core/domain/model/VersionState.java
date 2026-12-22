package dev.processplatform.process.core.domain.model;

/**
 * A versão ativa pode iniciar execuções; a desativada fica fora de novos
 * inícios e continua legível.
 */
public enum VersionState {
  ACTIVE("active"),
  DEACTIVATED("deactivated");

  private final String value;

  VersionState(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }
}
