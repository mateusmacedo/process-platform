package dev.processplatform.board.core.application.service;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardColumns;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardChecklist;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.ChecklistItem;
import dev.processplatform.board.core.domain.model.ChecklistItemId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * O item do checklist vira cartão filho: sai do checklist e nasce com o texto
 * dele como título, no fim da coluna do pai e com a herança da regra do
 * quadro. O pai e o filho são gravados juntos, com o quadro e a coluna, como
 * na criação ({@link CardBirth}); a coluna travada recusa.
 */
public final class ConvertChecklistItem {

  public static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  private static final String BUSY = "O cartão ou a coluna receberam outras"
      + " mudanças ao mesmo tempo. Tente de novo.";

  public record Command(CardTarget target, ChecklistItemId item) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(item, "item");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Columns columns;
  private final Cards cards;
  private final Supplier<CardId> ids;
  private final Clock clock;

  public ConvertChecklistItem(Grants grants, Boards boards, Columns columns,
      Cards cards, Supplier<CardId> ids, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.columns = Objects.requireNonNull(columns, "columns");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<CardView> execute(Command command) {
    CardId child = ids.get();
    CardTarget target = command.target();
    return grants.in(target.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .map(granted -> target.request().by(Actor.of(granted.person())))
        .flatMap(context -> WriteAttempts
            .retrying(cards, target.subject(context),
                () -> attempt(command, child, context), BUSY));
  }

  private Uni<CardView> attempt(Command command, CardId child,
      CommandContext context) {
    CardTarget target = command.target();
    Authorship by = new Authorship(target.workspace(), context.actor(),
        clock.instant());
    return CardLookup.requireLive(cards, target.workspace(), target.card())
        .invoke(parent -> CardPolicy.requireExpected(parent, target))
        .flatMap(parent -> BoardLookup
            .require(boards, target.workspace(), parent.board())
            .flatMap(board -> columns.of(target.workspace(), board.id())
                .map(found -> CardBirth.of(board, new BoardColumns(found),
                    birth(parent, command.item(), child, by), by))))
        .flatMap(creation -> WriteAttempts
            .stale(cards.create(creation, context))
            .map(card -> CardView.of(card, creation.board())));
  }

  private static CardBirth.Request birth(Card parent, ChecklistItemId item,
      CardId child, Authorship by) {
    ChecklistItem converted = parent.checklist().require(item);
    Change<Card> emptied = CardChecklist.convertChecklistItem(parent, item,
        child, by);
    return new CardBirth.Request(child, parent.column(), converted.text(), "",
        Optional.of(emptied));
  }
}
