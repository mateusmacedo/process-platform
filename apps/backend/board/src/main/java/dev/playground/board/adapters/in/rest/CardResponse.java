package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.application.service.CardView;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardTypeId;
import java.util.Map;

/**
 * NOTE: {@code code} é o código do cartão pelo prefixo atual do quadro
 * ({@code QD-12}); sem descrição, {@code description} é texto vazio. Sem tipo
 * do catálogo, {@code typeId} é {@code null}; {@code fields} traz os valores
 * dos campos do tipo, pelo nome, e o campo sem valor fica fora.
 * {@code revision} é a mesma do {@code ETag} que o cartão devolve ao ser lido,
 * criado ou alterado.
 */
public record CardResponse(String id, String boardId, String columnId,
    long number, String code, String title, String description,
    String typeId, Map<String, Object> fields, long revision) {

  static CardResponse of(CardView view) {
    Card card = view.card();
    return new CardResponse(card.id().value(), card.board().value(),
        card.column().value(), card.number(), view.code(), card.title(),
        card.description(), card.type().map(CardTypeId::value).orElse(null),
        card.fields().values(), card.revision().value());
  }
}
