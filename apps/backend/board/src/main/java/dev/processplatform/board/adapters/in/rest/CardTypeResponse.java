package dev.processplatform.board.adapters.in.rest;

import java.util.Map;

import dev.processplatform.board.core.domain.model.CardType;

/**
 * O tipo de cartão: {@code fields} é o recorte de JSON Schema dos campos, que
 * a rota dos campos aceita de volta, e {@code cardCount} conta os cartões do
 * tipo, inclusive os arquivados.
 */
public record CardTypeResponse(String id, String name, String color,
    Map<String, Object> fields, int cardCount, long revision) {

  static CardTypeResponse of(CardType type) {
    return new CardTypeResponse(type.id().value(), type.name(),
        type.color().value(), type.fields().toSchema(), type.usage(),
        type.revision().value());
  }
}
