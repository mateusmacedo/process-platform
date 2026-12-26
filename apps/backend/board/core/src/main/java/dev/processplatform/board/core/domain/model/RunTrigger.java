package dev.processplatform.board.core.domain.model;

import java.util.Optional;

/**
 * Como a execução começou: pelo movimento de uma pessoa para a coluna de
 * gatilho do vínculo ({@code column}), pelo início manual no cartão
 * ({@code manual}), por uma automação do quadro ({@code automation}) ou pela
 * ocorrência de um evento do processo ({@code event}).
 */
public enum RunTrigger {
  COLUMN("column"),
  MANUAL("manual"),
  AUTOMATION("automation"),
  EVENT("event");

  private final String value;

  RunTrigger(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  public static Optional<RunTrigger> of(String value) {
    for (RunTrigger trigger : values()) {
      if (trigger.value.equals(value)) {
        return Optional.of(trigger);
      }
    }
    return Optional.empty();
  }
}
