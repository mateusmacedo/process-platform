package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardNesting;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Solta o cartão do pai, que perde o filho na contagem na mesma gravação; o
 * cartão sem pai fica como está.
 */
public final class ClearCardParent {

  public static final BoardPermission REQUIRED = CardPolicy.REQUIRED;

  public record Command(CardTarget target) {

    public Command {
      Objects.requireNonNull(target, "target");
    }
  }

  private final CardPolicy policy;
  private final Cards cards;

  public ClearCardParent(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    this.policy = new CardPolicy(grants, boards, cards, clock);
    this.cards = Objects.requireNonNull(cards, "cards");
  }

  public Uni<CardView> execute(Command command) {
    return policy.nested(command.target(), (card, board, by) -> {
      if (card.parent().isEmpty()) {
        return Uni.createFrom().item(CardPolicy.Nesting.none(card));
      }
      return cards.find(command.target().workspace(), card.parent().get())
          .map(parent -> new CardPolicy.Nesting(
              CardNesting.unnest(card, Optional.ofNullable(parent), by),
              parent == null
                  ? List.of()
                  : List.of(parent.childLeft(card.column()))));
    });
  }
}
