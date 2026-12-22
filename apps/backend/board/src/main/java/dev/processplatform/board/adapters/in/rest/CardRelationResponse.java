package dev.processplatform.board.adapters.in.rest;

import dev.processplatform.board.core.application.service.RelatedCard;

/**
 * NOTE: o cartão da outra ponta da relação como está agora: {@code code} pelo
 * prefixo atual do quadro dele ({@code PES-3}), o título, o quadro, com o
 * nome, e se está arquivado.
 */
public record CardRelationResponse(String cardId, String code, String title,
    String boardId, String boardName, boolean archived) {

  static CardRelationResponse of(RelatedCard related) {
    return new CardRelationResponse(related.id().value(), related.code(),
        related.title(), related.board().id().value(), related.board().name(),
        related.archived());
  }
}
