package dev.playground.board.core.application.service;

import dev.playground.board.core.domain.model.CardLegacy;
import dev.playground.board.core.domain.model.LegacyField;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.Cards;
import dev.playground.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.util.Objects;

/** Tira do cartão um campo de transição (ADR 0028). */
public final class ClearCardLegacy {

  public record Command(CardTarget target, LegacyField field) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(field, "field");
    }
  }

  private final CardPolicy policy;

  public ClearCardLegacy(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    this.policy = new CardPolicy(grants, boards, cards, clock);
  }

  public Uni<CardView> execute(Command command) {
    return policy.apply(command.target(),
        (card, board, by) -> CardLegacy.clearLegacy(card, command.field(), by));
  }
}
