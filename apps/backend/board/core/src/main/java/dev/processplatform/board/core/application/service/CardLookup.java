package dev.processplatform.board.core.application.service;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Cards;
import io.smallrye.mutiny.Uni;

/**
 * Lê o cartão do workspace do pedido. O cartão de outro workspace responde
 * como inexistente, sem revelar que existe (ADR 0033).
 */
final class CardLookup {

  private CardLookup() {
  }

  static Uni<Card> require(Cards cards, WorkspaceId workspace, CardId id) {
    return cards.find(workspace, id).onItem().ifNull()
        .failWith(() -> BoardError.notFound("Cartão não encontrado"));
  }

  /**
   * O cartão do workspace que ainda está nas colunas; o arquivado recusa a
   * mudança com {@code conflict}.
   */
  static Uni<Card> requireLive(Cards cards, WorkspaceId workspace,
      CardId id) {
    return require(cards, workspace, id).invoke(Card::requireLive);
  }
}
