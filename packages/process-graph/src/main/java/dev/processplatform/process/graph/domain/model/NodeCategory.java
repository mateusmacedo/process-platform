package dev.processplatform.process.graph.domain.model;

/** Grupo do tipo de nó na biblioteca do editor. */
public enum NodeCategory {
  EVENTS("events"),
  ACTIVITIES("activities"),
  GATEWAYS("gateways"),
  NOTES("notes");

  private final String value;

  NodeCategory(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }
}
