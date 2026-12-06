package dev.playground.board.adapters.in.rest;

import com.fasterxml.jackson.databind.JsonNode;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.LegacyField;
import java.util.List;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * NOTE: {@code revision} é a mesma do cabeçalho {@code ETag}, e quem altera ou
 * exclui o quadro a devolve no {@code If-Match}. {@code doneColumnId} é nulo
 * enquanto o quadro não tem coluna de conclusão; {@code labels} é o catálogo
 * de etiquetas, na ordem em que foram criadas. {@code legacyBindings} é o
 * campo de transição do motor de processos do painel, como foi gravado, ou
 * {@code null}.
 */
public record BoardResponse(String id, String name, String codePrefix,
    List<String> rules, @Schema(nullable = true) String doneColumnId,
    List<LabelResponse> labels,
    long cardCount, @Schema(nullable = true) JsonNode legacyBindings,
    long revision) {

  static BoardResponse of(Board board) {
    return new BoardResponse(board.id().value(), board.name(),
        board.codePrefix().value(), BoardRuleNames.of(board.rules()),
        board.doneColumn().map(ColumnId::value).orElse(null),
        board.labels().ordered().stream().map(LabelResponse::of).toList(),
        board.cardCount(),
        RawJson.readOrNull(board.legacy().value(LegacyField.BINDINGS)),
        board.revision().value());
  }
}
