package dev.processplatform.process.core.domain.model;

/** O que aconteceu com um elemento entre duas revisões do desenho. */
public enum RevisionChange {
  ADDED("added"),
  REMOVED("removed"),
  CHANGED("changed");

  private final String value;

  RevisionChange(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }
}
