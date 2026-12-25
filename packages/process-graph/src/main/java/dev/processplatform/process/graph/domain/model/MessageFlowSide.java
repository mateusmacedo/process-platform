package dev.processplatform.process.graph.domain.model;

/**
 * De que lado de um fluxo de mensagem o tipo de nó pode ficar, pela Table 7.4
 * do BPMN: de nenhum, só na origem, só no destino ou nos dois.
 */
public enum MessageFlowSide {
  NONE("none"),
  SOURCE("source"),
  TARGET("target"),
  BOTH("both");

  private final String value;

  MessageFlowSide(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  /** O fluxo de mensagem pode sair de um nó do tipo. */
  public boolean allowsSource() {
    return this == SOURCE || this == BOTH;
  }

  /** O fluxo de mensagem pode chegar a um nó do tipo. */
  public boolean allowsTarget() {
    return this == TARGET || this == BOTH;
  }
}
