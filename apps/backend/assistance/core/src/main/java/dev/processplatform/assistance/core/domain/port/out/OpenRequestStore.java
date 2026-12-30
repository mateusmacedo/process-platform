package dev.processplatform.assistance.core.domain.port.out;

import dev.processplatform.assistance.core.domain.model.OpenRequests;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** Guarda os pedidos abertos de cada pessoa em cada workspace. */
public interface OpenRequestStore {

  /** Os pedidos da pessoa; nenhum, na versão zero, quando nunca pediu. */
  Uni<OpenRequests> of(WorkspaceId workspace, PersonId person);

  /**
   * Grava se a versão guardada ainda for a anterior à de {@code changed};
   * {@code false} quando outra gravação chegou primeiro.
   */
  Uni<Boolean> save(WorkspaceId workspace, PersonId person,
      OpenRequests changed);

  /** Registra a vaga que perdeu a corrida em todas as {@code attempts}. */
  void gaveUp(WorkspaceId workspace, SuggestionId suggestion, int attempts);

  /** Registra a vaga que não pôde ser devolvida e fica até o prazo dela. */
  void keptUntilDeadline(WorkspaceId workspace, SuggestionId suggestion,
      Throwable cause);
}
