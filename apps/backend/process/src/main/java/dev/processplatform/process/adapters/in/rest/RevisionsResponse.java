package dev.processplatform.process.adapters.in.rest;

import java.util.List;

import dev.processplatform.process.core.domain.model.DraftRevision;

/** O histórico do rascunho, da revisão mais nova para a mais antiga. */
public record RevisionsResponse(List<RevisionResponse> items) {

  static RevisionsResponse of(List<DraftRevision> revisions) {
    return new RevisionsResponse(revisions.stream()
        .map(RevisionResponse::summaryOf).toList());
  }
}
