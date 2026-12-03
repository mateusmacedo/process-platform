package dev.playground.process.adapters.in.rest;

import java.util.List;

/** Uma página da lista; {@code nextCursor} é nulo na última. */
public record ProcessesResponse(List<Object> items, String nextCursor) {

  static ProcessesResponse empty() {
    return new ProcessesResponse(List.of(), null);
  }
}
