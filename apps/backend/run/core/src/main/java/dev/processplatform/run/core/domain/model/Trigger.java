package dev.processplatform.run.core.domain.model;

/**
 * Como a execução começou: pelo movimento de uma pessoa para a coluna de
 * gatilho, pelo início manual no cartão, por uma automação do quadro ou pelo
 * evento de um Início do processo.
 */
public enum Trigger {
  COLUMN("column"),
  MANUAL("manual"),
  AUTOMATION("automation"),
  EVENT("event");

  private final String value;

  Trigger(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }
}
