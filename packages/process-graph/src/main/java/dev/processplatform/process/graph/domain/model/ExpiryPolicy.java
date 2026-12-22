package dev.processplatform.process.graph.domain.model;

/**
 * O que acontece quando vence o prazo de atendimento da tarefa humana ou da
 * aprovação (ADR 0043): seguir pela saída do prazo expirado, abrir um
 * incidente para uma pessoa resolver ou reabrir a etapa com outro
 * responsável.
 *
 * <p>
 * NOTE: o campo ausente, e o valor desconhecido que a validação aponta, valem
 * a saída do prazo expirado, a regra das versões publicadas antes do campo.
 */
public enum ExpiryPolicy {
  EXPIRED_PATH("expired-path"),
  OPEN_INCIDENT("open-incident"),
  REASSIGN("reassign");

  private final String value;

  ExpiryPolicy(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  /** A política escrita no nó, ou a saída do prazo expirado sem uma. */
  public static ExpiryPolicy of(NodeData data) {
    String written = data.text(NodeField.ON_EXPIRY);
    for (ExpiryPolicy policy : values()) {
      if (policy.value.equals(written)) {
        return policy;
      }
    }
    return EXPIRED_PATH;
  }
}
