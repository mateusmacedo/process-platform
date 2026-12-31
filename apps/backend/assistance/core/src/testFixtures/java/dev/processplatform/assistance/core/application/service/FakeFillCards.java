package dev.processplatform.assistance.core.application.service;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.assistance.core.domain.model.FillCard;
import dev.processplatform.assistance.core.domain.model.FillSamples;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.FillCards;
import io.smallrye.mutiny.Uni;

/** O cartão como o {@code board} o devolveria a quem pede. */
public final class FakeFillCards implements FillCards {

  private final List<String> calls = new ArrayList<>();
  private FillCard card = FillSamples.card();

  public List<String> calls() {
    return List.copyOf(calls);
  }

  public void answer(FillCard next) {
    card = next;
  }

  @Override
  public Uni<FillCard> read(WorkspaceId workspace, String cardId) {
    calls.add("read " + cardId);
    return Uni.createFrom().item(card);
  }
}
