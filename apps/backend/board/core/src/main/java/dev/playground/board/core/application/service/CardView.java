package dev.playground.board.core.application.service;

import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.Card;
import java.util.Objects;

/** O cartão com o código ({@code QD-12}) pelo prefixo atual do quadro. */
public record CardView(Card card, String code) {

  public CardView {
    Objects.requireNonNull(card, "card");
    Objects.requireNonNull(code, "code");
  }

  static CardView of(Card card, Board board) {
    return new CardView(card, card.code(board.codePrefix()));
  }
}
