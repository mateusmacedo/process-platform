package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.application.service.ListBoards;
import java.util.List;

/** Uma página da lista; {@code nextCursor} é nulo na última. */
public record BoardsResponse(List<BoardResponse> items, String nextCursor) {

  static BoardsResponse of(ListBoards.Page page) {
    return new BoardsResponse(
        page.boards().stream().map(BoardResponse::of).toList(),
        page.nextCursor());
  }
}
