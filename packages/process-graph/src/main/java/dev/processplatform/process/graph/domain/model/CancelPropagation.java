package dev.processplatform.process.graph.domain.model;

/**
 * O que acontece com a execução filha quando a mãe é cancelada (ADR 0043):
 * cancelar a filha junto, e a mãe só fecha depois que ela fecha, ou deixar a
 * filha terminar sozinha.
 *
 * <p>
 * NOTE: o campo ausente, e o valor desconhecido que a validação aponta, valem
 * cancelar junto, o padrão.
 */
public enum CancelPropagation {
  CANCEL("cancel"),
  LET_FINISH("let-finish");

  private final String value;

  CancelPropagation(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  /** A política escrita no nó, ou cancelar junto sem uma. */
  public static CancelPropagation of(NodeData data) {
    String written = data.text(NodeField.CANCEL_PROPAGATION);
    for (CancelPropagation policy : values()) {
      if (policy.value.equals(written)) {
        return policy;
      }
    }
    return CANCEL;
  }
}
