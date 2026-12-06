package dev.playground.board.adapters.in.rest;

import com.fasterxml.jackson.databind.JsonNode;
import dev.playground.board.core.application.service.ViewBoard;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.LegacyField;
import java.util.List;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * O quadro como a leitura dele devolve: os campos de {@link BoardResponse},
 * as colunas, na ordem da tela, e os tipos de cartão, na ordem em que foram
 * criados.
 */
public record BoardDetailsResponse(String id, String name, String codePrefix,
    List<String> rules, @Schema(nullable = true) String doneColumnId,
    List<LabelResponse> labels,
    long cardCount, @Schema(nullable = true) JsonNode legacyBindings,
    long revision,
    List<ColumnResponse> columns, List<CardTypeResponse> cardTypes) {

  static BoardDetailsResponse of(ViewBoard.View view) {
    Board board = view.board();
    return new BoardDetailsResponse(board.id().value(), board.name(),
        board.codePrefix().value(), BoardRuleNames.of(board.rules()),
        board.doneColumn().map(ColumnId::value).orElse(null),
        board.labels().ordered().stream().map(LabelResponse::of).toList(),
        board.cardCount(),
        RawJson.readOrNull(board.legacy().value(LegacyField.BINDINGS)),
        board.revision().value(),
        view.columns().ordered().stream().map(ColumnResponse::of).toList(),
        view.cardTypes().ordered().stream().map(CardTypeResponse::of)
            .toList());
  }
}
