package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardScheduling;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Põe o prazo do cartão na data; trocar a data mantém a marca de prazo
 * cumprido, como no painel.
 */
public final class SetCardDue {

  public static final BoardPermission REQUIRED = CardPolicy.REQUIRED;

  public record Command(CardTarget target, LocalDate date) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(date, "date");
    }
  }

  private final CardPolicy policy;

  public SetCardDue(Grants grants, Boards boards, Cards cards, Clock clock) {
    this.policy = new CardPolicy(grants, boards, cards, clock);
  }

  public Uni<CardView> execute(Command command) {
    return policy.apply(command.target(),
        (card, board, by) -> CardScheduling.scheduleDue(card, command.date(),
            by));
  }
}
