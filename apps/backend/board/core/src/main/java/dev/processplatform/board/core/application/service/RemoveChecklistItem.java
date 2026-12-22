package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardChecklist;
import dev.processplatform.board.core.domain.model.ChecklistItemId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** Tira o item do checklist do cartão. */
public final class RemoveChecklistItem {

  public static final BoardPermission REQUIRED = CardPolicy.REQUIRED;

  public record Command(CardTarget target, ChecklistItemId item) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(item, "item");
    }
  }

  private final CardPolicy policy;

  public RemoveChecklistItem(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    this.policy = new CardPolicy(grants, boards, cards, clock);
  }

  public Uni<CardView> execute(Command command) {
    return policy.apply(command.target(),
        (card, board, by) -> CardChecklist.removeChecklistItem(card,
            command.item(), by));
  }
}
