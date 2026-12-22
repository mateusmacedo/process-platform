package dev.processplatform.board.core.application.service;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import io.smallrye.mutiny.Uni;

/**
 * Lê o quadro do workspace do pedido. O quadro de outro workspace responde
 * como inexistente, sem revelar que existe (ADR 0033).
 */
final class BoardLookup {

  private BoardLookup() {
  }

  static Uni<Board> require(Boards boards, WorkspaceId workspace,
      BoardId id) {
    return boards.find(workspace, id).onItem().ifNull()
        .failWith(() -> BoardError.notFound("Quadro não encontrado"));
  }
}
