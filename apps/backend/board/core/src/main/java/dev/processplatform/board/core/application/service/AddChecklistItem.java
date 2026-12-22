package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.function.Supplier;

import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardChecklist;
import dev.processplatform.board.core.domain.model.ChecklistItemId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** Acrescenta o item, ainda não feito, no fim do checklist do cartão. */
public final class AddChecklistItem {

  public static final BoardPermission REQUIRED = CardPolicy.REQUIRED;

  public record Command(CardTarget target, String text) {

    public Command {
      Objects.requireNonNull(target, "target");
    }
  }

  private final CardPolicy policy;
  private final Supplier<ChecklistItemId> ids;

  public AddChecklistItem(Grants grants, Boards boards, Cards cards,
      Supplier<ChecklistItemId> ids, Clock clock) {
    this.policy = new CardPolicy(grants, boards, cards, clock);
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  public Uni<CardView> execute(Command command) {
    ChecklistItemId item = ids.get();
    return policy.apply(command.target(), (card, board,
        by) -> CardChecklist.addChecklistItem(card, item, command.text(), by));
  }
}
