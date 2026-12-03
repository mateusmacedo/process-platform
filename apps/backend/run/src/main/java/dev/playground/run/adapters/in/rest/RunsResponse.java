package dev.playground.run.adapters.in.rest;

import java.util.List;

/** Uma página da lista; {@code nextCursor} é nulo na última. */
public record RunsResponse(List<Object> items, String nextCursor) {

  static RunsResponse empty() {
    return new RunsResponse(List.of(), null);
  }
}
