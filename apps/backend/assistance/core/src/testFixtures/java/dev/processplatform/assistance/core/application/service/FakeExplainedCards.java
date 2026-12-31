package dev.processplatform.assistance.core.application.service;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.assistance.core.domain.model.PathExplanationCard;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.ExplainedCards;
import io.smallrye.mutiny.Uni;

/** O cartão no {@code board}, com a falha ou o silêncio que o teste pedir. */
public final class FakeExplainedCards implements ExplainedCards {

  private final List<String> calls = new ArrayList<>();
  private RuntimeException failure;
  private boolean silent;

  public List<String> calls() {
    return List.copyOf(calls);
  }

  public void failWith(RuntimeException error) {
    failure = error;
  }

  public void neverAnswer() {
    silent = true;
  }

  @Override
  public Uni<PathExplanationCard> read(WorkspaceId workspace, String cardId) {
    calls.add("read " + cardId);
    if (silent) {
      return Uni.createFrom().nothing();
    }
    return failure == null
        ? Uni.createFrom().item(PathSamples.card())
        : Uni.createFrom().failure(failure);
  }
}
