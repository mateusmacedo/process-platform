package dev.playground.process.adapters.in.rest;

import dev.playground.process.core.domain.model.DraftRevision;
import java.util.List;

/** O histórico do rascunho, da revisão mais nova para a mais antiga. */
public record RevisionsResponse(List<RevisionResponse> items) {

  static RevisionsResponse of(List<DraftRevision> revisions) {
    return new RevisionsResponse(revisions.stream()
        .map(RevisionResponse::summaryOf).toList());
  }
}
