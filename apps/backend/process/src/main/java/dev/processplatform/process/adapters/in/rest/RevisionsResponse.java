package dev.processplatform.process.adapters.in.rest;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.core.domain.model.DraftRevision;
import dev.processplatform.process.core.domain.model.Page;

/** O histórico do rascunho, da revisão mais nova para a mais antiga. */
public record RevisionsResponse(List<RevisionResponse> items,
    @JsonInclude(JsonInclude.Include.NON_NULL) String nextCursor) {

  static RevisionsResponse of(Page<DraftRevision> revisions) {
    return new RevisionsResponse(revisions.items().stream()
        .map(RevisionResponse::summaryOf).toList(), revisions.nextCursor());
  }
}
