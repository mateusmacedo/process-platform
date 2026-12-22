package dev.processplatform.process.core.domain.model;

import java.util.List;
import java.util.Objects;

/** Uma página de uma lista; {@code nextCursor} é nulo na última. */
public record Page<T>(List<T> items, String nextCursor) {

  public Page {
    Objects.requireNonNull(items, "items");
    items = List.copyOf(items);
  }
}
