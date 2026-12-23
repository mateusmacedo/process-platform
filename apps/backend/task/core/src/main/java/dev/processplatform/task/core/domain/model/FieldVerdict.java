package dev.processplatform.task.core.domain.model;

/** O veredito da API sobre o valor de um campo (ADR 0054). */
public enum FieldVerdict {
  ACCEPTED("accepted"),
  REFUSED("refused"),
  UNAVAILABLE("unavailable");

  private final String value;

  FieldVerdict(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }
}
