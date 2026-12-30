package dev.processplatform.assistance.core.application.service;

import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.Suggestions;
import io.smallrye.mutiny.Uni;

/**
 * Uma corrida entre duas execuções: a primeira leitura devolve o que o teste
 * mandar, já atrasado (nulo é não ver a sugestão), e o resto vai à tabela.
 */
public final class StaleSuggestions implements Suggestions {

  private final Suggestions stored;
  private final Suggestion seen;
  private boolean first = true;

  public StaleSuggestions(Suggestions stored, Suggestion seen) {
    this.stored = stored;
    this.seen = seen;
  }

  @Override
  public Uni<Suggestion> find(WorkspaceId workspace, SuggestionId id) {
    if (first) {
      first = false;
      return Uni.createFrom().item(seen);
    }
    return stored.find(workspace, id);
  }

  @Override
  public Uni<Boolean> create(Suggestion suggestion) {
    return stored.create(suggestion);
  }

  @Override
  public Uni<Boolean> claim(Suggestion attempted) {
    return stored.claim(attempted);
  }

  @Override
  public Uni<Boolean> conclude(Suggestion concluded) {
    return stored.conclude(concluded);
  }

  @Override
  public Uni<Boolean> concludeAttempt(Suggestion concluded) {
    return stored.concludeAttempt(concluded);
  }

  @Override
  public Uni<Void> discardParts(WorkspaceId workspace, SuggestionId id) {
    return stored.discardParts(workspace, id);
  }
}
