package dev.processplatform.access.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Fato da exclusão lógica de um workspace (ADR 0046): qual workspace, quem
 * excluiu, quando e a correlação do pedido que excluiu. O repositório o grava
 * junto da exclusão, numa gravação só, para os outros serviços agirem sobre o
 * que ainda roda no workspace.
 */
public record WorkspaceDeleted(WorkspaceId workspace, PersonId deletedBy,
    Instant occurredAt, String correlationId) {

  public WorkspaceDeleted {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(deletedBy, "deletedBy");
    Objects.requireNonNull(occurredAt, "occurredAt");
    Objects.requireNonNull(correlationId, "correlationId");
    if (correlationId.isBlank()) {
      throw new IllegalArgumentException(
          "a correlação da exclusão não pode ser vazia");
    }
  }
}
