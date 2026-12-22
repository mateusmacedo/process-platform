package dev.processplatform.process.graph.domain.model;

/** Quantas ligações o nó aceita chegando: nenhuma, uma ou várias. */
public enum InputLimit {
  NONE("none"),
  ONE("one"),
  MANY("many");

  private final String value;

  InputLimit(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }
}
