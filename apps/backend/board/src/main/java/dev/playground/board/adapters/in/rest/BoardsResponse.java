package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.application.service.ListBoards;
import java.util.List;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Uma página da lista; {@code nextCursor} é nulo na última. */
public record BoardsResponse(List<BoardResponse> items,
    @Schema(nullable = true) String nextCursor) {

  static BoardsResponse of(ListBoards.Page page) {
    return new BoardsResponse(
        page.boards().stream().map(BoardResponse::of).toList(),
        page.nextCursor());
  }
}
