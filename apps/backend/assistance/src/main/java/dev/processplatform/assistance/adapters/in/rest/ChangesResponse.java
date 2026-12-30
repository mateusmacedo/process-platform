package dev.processplatform.assistance.adapters.in.rest;

import java.util.List;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.assistance.core.domain.model.SuggestionChanges;

/** As sugestões que mudaram depois do cursor. */
public record ChangesResponse(List<Item> items, String cursor,
    boolean hasMore) {

  /** NOTE: o recurso vem aninhado, como nos outros donos do canal. */
  public record Item(Resource resource) {
  }

  /** O recurso que mudou e a revisão que ele ganhou. */
  @Schema(name = "ChangeResource")
  public record Resource(@Schema(enumeration = {
      "suggestion"}) String type,
      String id, long revision) {
  }

  static ChangesResponse of(SuggestionChanges found) {
    return new ChangesResponse(
        found.changes().stream()
            .map(change -> new Item(new Resource("suggestion",
                change.id().value(), change.revision())))
            .toList(),
        found.cursor(), found.hasMore());
  }
}
