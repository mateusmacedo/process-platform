package dev.processplatform.assistance.adapters.in.rest;

import java.util.List;

import dev.processplatform.assistance.core.domain.model.Suggestion;

/** Os pedidos que ainda aguardam resposta. */
public record SuggestionListResponse(List<Item> items) {

  public record Item(String id) {
  }

  static SuggestionListResponse of(List<Suggestion> found) {
    return new SuggestionListResponse(
        found.stream().map(item -> new Item(item.id().value())).toList());
  }
}
