package dev.processplatform.board.adapters.in.rest;

import dev.processplatform.board.core.application.service.BoardLabelView;

/**
 * A etiqueta que o comando criou ou mudou. NOTE: a etiqueta mora no quadro, e
 * {@code revision} é a revisão nova do quadro, a mesma do {@code ETag}, que
 * volta no {@code If-Match} da próxima mudança de etiqueta.
 */
public record BoardLabelResponse(String id, String name, String color,
    long revision) {

  static BoardLabelResponse of(BoardLabelView view) {
    return new BoardLabelResponse(view.label().id().value(),
        view.label().name(), view.label().color().value(),
        view.board().revision().value());
  }
}
