package dev.playground.task.adapters.in.rest;

import java.util.List;

/** Uma página da lista; {@code nextCursor} é nulo na última. */
public record TasksResponse(List<Object> items, String nextCursor) {

  static TasksResponse empty() {
    return new TasksResponse(List.of(), null);
  }
}
