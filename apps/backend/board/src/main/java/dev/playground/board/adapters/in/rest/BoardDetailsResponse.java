package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.application.service.ViewBoard;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.ColumnId;
import java.util.List;

/**
 * O quadro como a leitura dele devolve: os campos de {@link BoardResponse} e
 * as colunas, na ordem da tela.
 */
public record BoardDetailsResponse(String id, String name, String codePrefix,
    List<String> rules, String doneColumnId, long cardCount, long revision,
    List<ColumnResponse> columns) {

  static BoardDetailsResponse of(ViewBoard.View view) {
    Board board = view.board();
    return new BoardDetailsResponse(board.id().value(), board.name(),
        board.codePrefix().value(), BoardRuleNames.of(board.rules()),
        board.doneColumn().map(ColumnId::value).orElse(null),
        board.cardCount(), board.revision().value(),
        view.columns().ordered().stream().map(ColumnResponse::of).toList());
  }
}
