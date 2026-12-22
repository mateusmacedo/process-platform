package dev.processplatform.board.adapters.in.rest;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.board.core.application.service.ListCards;

/**
 * Uma página da coluna; {@code nextCursor} é nulo na última. Com busca, a
 * página pode vir com menos cartões, ou nenhum, e ainda ter a seguinte.
 */
public record CardsResponse(List<CardResponse> items,
    @Schema(nullable = true) String nextCursor) {

  static CardsResponse of(ListCards.Page page) {
    return new CardsResponse(
        page.cards().stream().map(CardResponse::of).toList(),
        page.nextCursor());
  }
}
