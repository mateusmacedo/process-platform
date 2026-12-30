package dev.processplatform.assistance.core.domain.model;

import java.util.Objects;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.process.graph.domain.model.Graph;

/** O rascunho do processo como está salvo, com a revisão dele. */
public record DraftSnapshot(long revision, Graph design) {

  public DraftSnapshot {
    Objects.requireNonNull(design, "design");
  }

  /** Recusa o pedido feito sobre um rascunho que já mudou no servidor. */
  public void requireRevision(long expected) {
    if (revision != expected) {
      throw AssistanceError.draftChanged();
    }
  }
}
