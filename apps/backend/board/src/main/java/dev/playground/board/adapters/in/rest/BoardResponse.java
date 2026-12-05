package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.ColumnId;
import java.util.List;

/**
 * NOTE: {@code revision} é a mesma do cabeçalho {@code ETag}, e quem altera ou
 * exclui o quadro a devolve no {@code If-Match}. {@code doneColumnId} é nulo
 * enquanto o quadro não tem coluna de conclusão.
 */
public record BoardResponse(String id, String name, String codePrefix,
    List<String> rules, String doneColumnId, long cardCount, long revision) {

  static BoardResponse of(Board board) {
    return new BoardResponse(board.id().value(), board.name(),
        board.codePrefix().value(), BoardRuleNames.of(board.rules()),
        board.doneColumn().map(ColumnId::value).orElse(null),
        board.cardCount(), board.revision().value());
  }
}
