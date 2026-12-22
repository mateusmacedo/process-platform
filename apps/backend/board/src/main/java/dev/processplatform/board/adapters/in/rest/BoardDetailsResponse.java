package dev.processplatform.board.adapters.in.rest;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.board.core.application.service.ViewBoard;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.ColumnId;

/**
 * O quadro como a leitura dele devolve: os campos de {@link BoardResponse},
 * as colunas, na ordem da tela, e os tipos de cartão, na ordem em que foram
 * criados.
 */
public record BoardDetailsResponse(String id, String name, String codePrefix,
    List<String> rules, @Schema(nullable = true) String doneColumnId,
    List<LabelResponse> labels,
    long cardCount, long revision,
    List<ColumnResponse> columns, List<CardTypeResponse> cardTypes) {

  static BoardDetailsResponse of(ViewBoard.View view) {
    Board board = view.board();
    return new BoardDetailsResponse(board.id().value(), board.name(),
        board.codePrefix().value(), BoardRuleNames.of(board.rules()),
        board.doneColumn().map(ColumnId::value).orElse(null),
        board.labels().ordered().stream().map(LabelResponse::of).toList(),
        board.cardCount(), board.revision().value(),
        view.columns().ordered().stream().map(ColumnResponse::of).toList(),
        view.cardTypes().ordered().stream().map(CardTypeResponse::of)
            .toList());
  }
}
