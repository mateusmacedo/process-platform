package dev.processplatform.assistance.core.domain.model;

import java.util.List;

/** Uma página de mudanças e o cursor de onde ler a seguinte. */
public record SuggestionChanges(List<SuggestionChange> changes, String cursor,
    boolean hasMore) {

  public SuggestionChanges {
    changes = List.copyOf(changes);
  }
}
