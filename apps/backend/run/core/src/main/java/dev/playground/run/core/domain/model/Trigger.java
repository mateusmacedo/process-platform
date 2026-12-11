package dev.playground.run.core.domain.model;

/**
 * Como a execução começou: pelo movimento de uma pessoa para a coluna de
 * gatilho ou pelo início manual no cartão.
 */
public enum Trigger {
  COLUMN("column"),
  MANUAL("manual");

  private final String value;

  Trigger(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }
}
