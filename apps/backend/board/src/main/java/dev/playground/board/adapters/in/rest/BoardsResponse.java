package dev.playground.board.adapters.in.rest;

import java.util.List;

/** Uma página da lista; {@code nextCursor} é nulo na última. */
public record BoardsResponse(List<Object> items, String nextCursor) {

  static BoardsResponse empty() {
    return new BoardsResponse(List.of(), null);
  }
}
