package dev.playground.board.core.application.service;

import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.LabelId;
import java.util.List;
import java.util.Objects;

/**
 * O cartão com o código ({@code QD-12}) pelo prefixo atual do quadro e as
 * etiquetas que o catálogo do quadro ainda tem.
 */
public record CardView(Card card, String code, List<LabelId> labels) {

  public CardView {
    Objects.requireNonNull(card, "card");
    Objects.requireNonNull(code, "code");
    labels = List.copyOf(labels);
  }

  public static CardView of(Card card, Board board) {
    return new CardView(card, card.code(board.codePrefix()),
        card.labelsIn(board.labels()));
  }
}
