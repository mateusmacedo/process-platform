package dev.processplatform.board.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.LabelId;

/**
 * O cartão com o código ({@code QD-12}) pelo prefixo atual do quadro, as
 * etiquetas que o catálogo do quadro ainda tem e quantos filhos diretos estão
 * na coluna de conclusão atual do quadro (nenhum, sem ela).
 */
public record CardView(Card card, String code, List<LabelId> labels,
    int doneChildren) {

  public CardView {
    Objects.requireNonNull(card, "card");
    Objects.requireNonNull(code, "code");
    labels = List.copyOf(labels);
  }

  public static CardView of(Card card, Board board) {
    return new CardView(card, card.code(board.codePrefix()),
        card.labelsIn(board.labels()),
        card.children().doneIn(board.doneColumn()));
  }
}
