package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.LabelId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** Põe no cartão uma etiqueta do catálogo do quadro dele. */
public final class AddCardLabel {

  public static final BoardPermission REQUIRED = CardPolicy.REQUIRED;

  public record Command(CardTarget target, LabelId label) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(label, "label");
    }
  }

  private final CardPolicy policy;

  public AddCardLabel(Grants grants, Boards boards, Cards cards, Clock clock) {
    this.policy = new CardPolicy(grants, boards, cards, clock);
  }

  public Uni<CardView> execute(Command command) {
    return policy.apply(command.target(), (card, board, by) -> card
        .addLabel(command.label(), board.labels(), by));
  }
}
