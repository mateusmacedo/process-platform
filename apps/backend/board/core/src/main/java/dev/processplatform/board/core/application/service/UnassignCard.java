package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardAssignment;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Tira o responsável do cartão sem consultar o {@code access}: vale também
 * para a pessoa que já saiu do workspace.
 */
public final class UnassignCard {

  public static final BoardPermission REQUIRED = CardPolicy.REQUIRED;

  private final CardPolicy policy;

  public UnassignCard(Grants grants, Boards boards, Cards cards, Clock clock) {
    this.policy = new CardPolicy(grants, boards, cards, clock);
  }

  public Uni<CardView> execute(CardTarget target) {
    Objects.requireNonNull(target, "target");
    return policy.apply(target,
        (card, board, by) -> CardAssignment.unassign(card, by));
  }
}
