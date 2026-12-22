package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardScheduling;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** Marca o prazo do cartão como cumprido; o cartão sem prazo recusa. */
public final class CompleteCardDue {

  public static final BoardPermission REQUIRED = CardPolicy.REQUIRED;

  private final CardPolicy policy;

  public CompleteCardDue(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    this.policy = new CardPolicy(grants, boards, cards, clock);
  }

  public Uni<CardView> execute(CardTarget target) {
    Objects.requireNonNull(target, "target");
    return policy.apply(target,
        (card, board, by) -> CardScheduling.completeDue(card, by));
  }
}
