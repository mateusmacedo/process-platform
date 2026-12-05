package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.application.service.ListCards;
import java.util.List;

/**
 * Uma página da coluna; {@code nextCursor} é nulo na última. Com busca, a
 * página pode vir com menos cartões, ou nenhum, e ainda ter a seguinte.
 */
public record CardsResponse(List<CardResponse> items, String nextCursor) {

  static CardsResponse of(ListCards.Page page) {
    return new CardsResponse(
        page.cards().stream().map(CardResponse::of).toList(),
        page.nextCursor());
  }
}
