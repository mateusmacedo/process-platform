package dev.processplatform.board.adapters.in.rest;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.board.core.application.service.ListBoards;

/** Uma página da lista; {@code nextCursor} é nulo na última. */
public record BoardsResponse(List<BoardResponse> items,
    @Schema(nullable = true) String nextCursor) {

  static BoardsResponse of(ListBoards.Page page) {
    return new BoardsResponse(
        page.boards().stream().map(BoardResponse::of).toList(),
        page.nextCursor());
  }
}
