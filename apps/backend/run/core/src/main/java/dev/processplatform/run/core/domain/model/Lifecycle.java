package dev.processplatform.run.core.domain.model;

/**
 * O ciclo de vida da execução: ativa, pausada pelo motor, em cancelamento
 * (pedido gravado, à espera do motor) ou encerrada com o resultado.
 */
public enum Lifecycle {
  ACTIVE("active"),
  PAUSED("paused"),
  CANCELLING("cancelling"),
  CLOSED("closed");

  private final String value;

  Lifecycle(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }
}
