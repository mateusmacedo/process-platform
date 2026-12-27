package dev.processplatform.board.core.domain.model;

/** O gatilho com o nome que o {@code binding.activated.v1} publica. */
public enum BindingTriggerKind {
  COLUMN("column"),
  EVENT("event");

  private final String value;

  BindingTriggerKind(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }
}
