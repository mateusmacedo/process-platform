package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardScheduling;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** Tira o prazo do cartão e a marca de prazo cumprido. */
public final class ClearCardDue {

  public static final BoardPermission REQUIRED = CardPolicy.REQUIRED;

  private final CardPolicy policy;

  public ClearCardDue(Grants grants, Boards boards, Cards cards, Clock clock) {
    this.policy = new CardPolicy(grants, boards, cards, clock);
  }

  public Uni<CardView> execute(CardTarget target) {
    Objects.requireNonNull(target, "target");
    return policy.apply(target,
        (card, board, by) -> CardScheduling.clearDue(card, by));
  }
}
