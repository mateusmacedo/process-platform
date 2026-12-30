package dev.processplatform.assistance.core.domain.model;

/** O que uma parte da sugestão traz. */
public enum PartKind {
  UNDERSTANDING("understanding"),
  OPERATION("operation"),
  QUESTION("question"),
  REVISION("revision"),
  EXAMPLE("example"),
  EXPLANATION("explanation");

  private final String value;

  PartKind(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }
}
