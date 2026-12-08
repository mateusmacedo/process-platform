package dev.playground.board.core.application.service;

import dev.playground.board.core.domain.model.CardLegacy;
import dev.playground.board.core.domain.model.LegacyValue;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.Cards;
import dev.playground.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.util.Objects;

/**
 * Guarda no cartão o valor de um campo de transição que o motor de processos
 * do painel mandou, sem ler (ADR 0028). O cartão arquivado recusa, como em
 * qualquer comando.
 */
public final class StoreCardLegacy {

  public record Command(CardTarget target, LegacyValue value) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(value, "value");
    }
  }

  private final CardPolicy policy;

  public StoreCardLegacy(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    this.policy = new CardPolicy(grants, boards, cards, clock);
  }

  public Uni<CardView> execute(Command command) {
    return policy.apply(command.target(),
        (card, board, by) -> CardLegacy.storeLegacy(card, command.value(), by));
  }
}
