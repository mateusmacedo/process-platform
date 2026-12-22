package dev.processplatform.board.core.application.service;

import java.util.Objects;

import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.Label;

/** A etiqueta do catálogo e o quadro como o comando o gravou. */
public record BoardLabelView(Board board, Label label) {

  public BoardLabelView {
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(label, "label");
  }
}
