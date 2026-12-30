package dev.processplatform.process.adapters.in.rest;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.core.domain.model.DraftRevision;

/**
 * Uma revisão do rascunho; o resumo do grafo ({@code hash}) só sai na lista
 * de revisões.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record RevisionResponse(String id, long number, String author,
    String at, String hash, Long restoredFrom) {

  static RevisionResponse of(DraftRevision revision) {
    return new RevisionResponse(revision.id().value(), revision.number(),
        revision.author().value(), revision.savedAt().toString(), null,
        revision.restoredFrom());
  }

  static RevisionResponse summaryOf(DraftRevision revision) {
    return new RevisionResponse(revision.id().value(), revision.number(),
        revision.author().value(), revision.savedAt().toString(),
        revision.graphHash().value(), revision.restoredFrom());
  }
}
