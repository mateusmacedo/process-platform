package dev.playground.board.core.application.service;

import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.Label;
import java.util.Objects;

/** A etiqueta do catálogo e o quadro como o comando o gravou. */
public record BoardLabelView(Board board, Label label) {

  public BoardLabelView {
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(label, "label");
  }
}
