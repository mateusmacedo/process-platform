package dev.processplatform.board.core.application.service;

import java.util.Map;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BindingOccurrences;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardBindings;

/**
 * Os vínculos em uso do quadro e, de cada um, as ocorrências que não viraram
 * cartão.
 */
public record BindingsOverview(BoardBindings bindings,
    Map<BindingKey, BindingOccurrences> occurrences) {

  public BindingsOverview {
    Objects.requireNonNull(bindings, "bindings");
    occurrences = Map.copyOf(occurrences);
  }

  public BindingOccurrences occurrencesOf(BoardBindingVersion binding) {
    return occurrences.getOrDefault(binding.key(), BindingOccurrences.none());
  }
}
