package dev.processplatform.assistance.adapters.in.rest;

import dev.processplatform.assistance.core.domain.model.Suggestion;

/** O estado em que o pedido ficou depois de cancelar ou parar. */
public record SuggestionStateResponse(String id, String status) {

  static SuggestionStateResponse of(Suggestion suggestion) {
    return new SuggestionStateResponse(suggestion.id().value(),
        suggestion.status().value());
  }
}
