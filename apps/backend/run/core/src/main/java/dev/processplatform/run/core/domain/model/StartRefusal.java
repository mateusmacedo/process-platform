package dev.processplatform.run.core.domain.model;

/** Por que uma ocorrência não pediu o cartão, com o código estável. */
public enum StartRefusal {
  /** A versão do processo foi desativada, ou não existe mais. */
  VERSION_INACTIVE("version-inactive"),
  /** A cadeia de execuções iniciadas por eventos passou do máximo. */
  CHAIN_TOO_DEEP("chain-too-deep");

  private final String value;

  StartRefusal(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }
}
