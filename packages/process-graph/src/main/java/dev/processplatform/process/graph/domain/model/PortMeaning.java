package dev.processplatform.process.graph.domain.model;

/** O que a passagem por uma porta de saída significa. */
public enum PortMeaning {
  NEXT("next"),
  CONDITION("condition"),
  PARALLEL("parallel"),
  RECEIVED("received"),
  EXPIRED("expired"),
  APPROVED("approved"),
  REJECTED("rejected"),
  EXHAUSTED("exhausted"),
  EXCEPTION("exception");

  private final String value;

  PortMeaning(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  /** A porta é um ramo de uma decisão ou de uma abertura. */
  public boolean isBranch() {
    return this == CONDITION || this == PARALLEL;
  }
}
