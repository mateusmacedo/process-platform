package dev.playground.board.core.application.service;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.Automation;
import dev.playground.board.core.domain.model.AutomationId;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Automations;
import io.smallrye.mutiny.Uni;

/**
 * Lê a automação do quadro e do workspace do pedido. Automação de outro
 * quadro ou de outro workspace responde como inexistente (ADR 0033).
 */
final class AutomationLookup {

  private AutomationLookup() {
  }

  static Uni<Automation> require(Automations automations,
      WorkspaceId workspace, BoardId board, AutomationId id) {
    return automations.find(workspace, board, id).onItem().ifNull()
        .failWith(() -> BoardError.notFound("Automação não encontrada"));
  }
}
