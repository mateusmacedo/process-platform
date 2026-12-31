package dev.processplatform.assistance.adapters.in.rest;

import dev.processplatform.assistance.core.domain.model.PathExplanationCard;
import dev.processplatform.assistance.core.application.service.FakeExplainedCards;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.ExplainedCards;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/** O cartão, sem chamar o board. */
@Mock
@ApplicationScoped
public class StubExplainedCards implements ExplainedCards {

  private FakeExplainedCards fake = new FakeExplainedCards();

  public void clear() {
    fake = new FakeExplainedCards();
  }

  public FakeExplainedCards fake() {
    return fake;
  }

  @Override
  public Uni<PathExplanationCard> read(WorkspaceId workspace, String cardId) {
    return fake.read(workspace, cardId);
  }
}
