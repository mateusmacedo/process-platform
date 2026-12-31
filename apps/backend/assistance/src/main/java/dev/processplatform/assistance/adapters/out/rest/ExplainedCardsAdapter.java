package dev.processplatform.assistance.adapters.out.rest;

import java.util.Optional;

import jakarta.enterprise.context.ApplicationScoped;

import org.eclipse.microprofile.rest.client.inject.RestClient;

import dev.processplatform.assistance.core.domain.model.PathExplanationCard;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.ExplainedCards;

import io.smallrye.mutiny.Uni;

/** Lê o cartão no {@code board}. */
@ApplicationScoped
public class ExplainedCardsAdapter implements ExplainedCards {

  private final BoardCardClient client;
  private final ExplanationQueries queries;

  ExplainedCardsAdapter(@RestClient BoardCardClient client,
      ExplanationQueries queries) {
    this.client = client;
    this.queries = queries;
  }

  @Override
  public Uni<PathExplanationCard> read(WorkspaceId workspace, String cardId) {
    return queries
        .ask("board",
            caller -> client.card(caller, workspace.value(), cardId))
        .map(card -> new PathExplanationCard(card.id(), card.boardId(),
            card.columnId(), Optional.ofNullable(card.typeId())));
  }
}
