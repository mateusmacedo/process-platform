package dev.processplatform.run.core.domain.model;

/**
 * Como a execução começou: pelo movimento de uma pessoa para a coluna de
 * gatilho, pelo início manual no cartão ou por uma automação do quadro.
 */
public enum Trigger {
  COLUMN("column"),
  MANUAL("manual"),
  AUTOMATION("automation");

  private final String value;

  Trigger(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }
}
