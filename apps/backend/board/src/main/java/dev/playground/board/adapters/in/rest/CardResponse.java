package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.application.service.CardView;
import dev.playground.board.core.domain.model.Card;

/**
 * NOTE: {@code code} é o código do cartão pelo prefixo atual do quadro
 * ({@code QD-12}); sem descrição, {@code description} é texto vazio.
 * {@code revision} é a mesma do {@code ETag} que o cartão devolve ao ser lido,
 * criado ou alterado.
 */
public record CardResponse(String id, String boardId, String columnId,
    long number, String code, String title, String description,
    long revision) {

  static CardResponse of(CardView view) {
    Card card = view.card();
    return new CardResponse(card.id().value(), card.board().value(),
        card.column().value(), card.number(), view.code(), card.title(),
        card.description(), card.revision().value());
  }
}
