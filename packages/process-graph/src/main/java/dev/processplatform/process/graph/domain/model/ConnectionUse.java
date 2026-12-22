package dev.processplatform.process.graph.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * A conexão que um bloco de atividade usa e o tipo que a atividade pede:
 * quem tem as conexões do workspace (o {@code process}) confere cada uso com
 * {@link #check} e grava o índice de uso na publicação (ADR 0044).
 */
public record ConnectionUse(Node node, String connectionId,
    String connectionType) {

  public ConnectionUse {
    Objects.requireNonNull(node, "node");
    Objects.requireNonNull(connectionId, "connectionId");
    Objects.requireNonNull(connectionType, "connectionType");
  }

  public String nodeId() {
    return node.id();
  }

  /**
   * O problema do uso diante do tipo da conexão no workspace, que é
   * {@code null} quando ela não existe nele; vazio quando o tipo é o que a
   * atividade pede.
   */
  public Optional<ActivityProblem> check(String typeInWorkspace) {
    if (typeInWorkspace == null) {
      return Optional.of(ActivityProblem.ofNode(
          ActivityProblem.Code.CONNECTION_UNKNOWN, node,
          "a conexão escolhida não existe neste espaço"));
    }
    if (!typeInWorkspace.equals(connectionType)) {
      return Optional.of(ActivityProblem.ofNode(
          ActivityProblem.Code.CONNECTION_TYPE_MISMATCH, node,
          "a conexão escolhida não é do tipo que a atividade usa"));
    }
    return Optional.empty();
  }
}
