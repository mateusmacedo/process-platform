package dev.processplatform.process.adapters.in.rest;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.core.domain.model.StoredDraft;

/** A revisão do rascunho e o documento do editor que ela guarda. */
public record DraftResponse(RevisionResponse revision, JsonNode document) {

  static DraftResponse of(StoredDraft draft) {
    return new DraftResponse(RevisionResponse.of(draft.revision()),
        ProcessDocuments.toJson(draft.document().json()));
  }
}
