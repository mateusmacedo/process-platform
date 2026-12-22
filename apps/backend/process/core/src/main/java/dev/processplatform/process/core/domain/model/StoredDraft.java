package dev.processplatform.process.core.domain.model;

import java.util.Objects;

/** Uma revisão do rascunho com o documento que ela guarda. */
public record StoredDraft(DraftRevision revision, ProcessDocument document) {

  public StoredDraft {
    Objects.requireNonNull(revision, "revision");
    Objects.requireNonNull(document, "document");
  }
}
