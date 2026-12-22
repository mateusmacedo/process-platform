package dev.processplatform.board.adapters.in.rest;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.ColumnId;

/**
 * NOTE: {@code revision} é a mesma do cabeçalho {@code ETag}, e quem altera ou
 * exclui o quadro a devolve no {@code If-Match}. {@code doneColumnId} é nulo
 * enquanto o quadro não tem coluna de conclusão; {@code labels} é o catálogo
 * de etiquetas, na ordem em que foram criadas.
 */
public record BoardResponse(String id, String name, String codePrefix,
    List<String> rules, @Schema(nullable = true) String doneColumnId,
    List<LabelResponse> labels,
    long cardCount, long revision) {

  static BoardResponse of(Board board) {
    return new BoardResponse(board.id().value(), board.name(),
        board.codePrefix().value(), BoardRuleNames.of(board.rules()),
        board.doneColumn().map(ColumnId::value).orElse(null),
        board.labels().ordered().stream().map(LabelResponse::of).toList(),
        board.cardCount(), board.revision().value());
  }
}
