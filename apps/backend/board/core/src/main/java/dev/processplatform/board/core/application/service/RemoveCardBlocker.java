package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardBlocking;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Tira o bloqueador do cartão; o cartão do bloqueador é lido só para o fato
 * levar o título dele.
 */
public final class RemoveCardBlocker {

  public static final BoardPermission REQUIRED = CardPolicy.REQUIRED;

  public record Command(CardTarget target, CardId blocker) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(blocker, "blocker");
    }
  }

  private final CardPolicy policy;
  private final Cards cards;

  public RemoveCardBlocker(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    this.policy = new CardPolicy(grants, boards, cards, clock);
    this.cards = Objects.requireNonNull(cards, "cards");
  }

  public Uni<CardView> execute(Command command) {
    CardId blockerId = command.blocker();
    return policy.planned(command.target(), (card, board, by) -> {
      if (!card.blockers().contains(blockerId)) {
        return Uni.createFrom().item(Change.<Card>none(card));
      }
      return cards.find(command.target().workspace(), blockerId)
          .map(blocker -> CardBlocking.removeBlocker(card, blockerId,
              Optional.ofNullable(blocker), by));
    });
  }
}
