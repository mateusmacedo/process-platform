package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * O que impede de publicar um bloco de atividade (ADR 0044), preso ao nó e,
 * nos campos da entrada, ao campo pelo nome ({@code itemId}), para a tela
 * mostrar junto da linha. Quem valida o traduz no problema da própria
 * fronteira; a mensagem, em PT-BR, já traz o nome do bloco.
 *
 * <p>
 * NOTE: {@code itemId} falta ({@code null}) nos problemas do bloco inteiro.
 */
public record ActivityProblem(Code code, String nodeId, String itemId,
    String message) {

  /** Os códigos estáveis, com o campo do nó a que cada um se refere. */
  public enum Code {
    ACTIVITY_MISSING("activity-missing", NodeField.ACTIVITY_TYPE),
    ACTIVITY_UNKNOWN("activity-unknown", NodeField.ACTIVITY_TYPE),
    ACTIVITY_NOT_MESSAGE("activity-not-message", NodeField.ACTIVITY_TYPE),
    CONNECTION_MISSING("connection-missing", NodeField.CONNECTION_ID),
    CONNECTION_UNKNOWN("connection-unknown", NodeField.CONNECTION_ID),
    CONNECTION_TYPE_MISMATCH("connection-type-mismatch",
        NodeField.CONNECTION_ID),
    ACTIVITY_INPUT_MISSING("activity-input-missing",
        NodeField.INPUT_MAPPINGS),
    ACTIVITY_INPUT_UNKNOWN("activity-input-unknown",
        NodeField.INPUT_MAPPINGS),
    ACTIVITY_INPUT_REPEATED("activity-input-repeated",
        NodeField.INPUT_MAPPINGS);

    private final String value;
    private final NodeField field;

    Code(String value, NodeField field) {
      this.value = value;
      this.field = field;
    }

    public String value() {
      return value;
    }

    public NodeField field() {
      return field;
    }
  }

  public ActivityProblem {
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(nodeId, "nodeId");
    Objects.requireNonNull(message, "message");
  }

  static ActivityProblem ofNode(Code code, Node node, String text) {
    return new ActivityProblem(code, node.id(), null, messageOf(node, text));
  }

  static ActivityProblem ofInput(Code code, Node node, String fieldName,
      String text) {
    return new ActivityProblem(code, node.id(), fieldName,
        messageOf(node, text));
  }

  private static String messageOf(Node node, String text) {
    return node.name() + ": " + text + ".";
  }
}
