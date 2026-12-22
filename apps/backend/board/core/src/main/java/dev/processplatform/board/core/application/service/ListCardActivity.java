package dev.processplatform.board.core.application.service;

import java.util.Objects;

import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.CardActivities;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Lista o histórico do cartão, do registro mais recente ao mais antigo, de
 * {@value #PAGE_SIZE} em {@value #PAGE_SIZE}. O cartão arquivado continua com
 * o histórico, como a leitura dele.
 */
public final class ListCardActivity {

  static final int PAGE_SIZE = 20;

  /** NOTE: {@code cursor} é {@code null} na primeira página. */
  public record Command(WorkspaceId workspace, CardId card, String cursor) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(card, "card");
    }
  }

  private final Grants grants;
  private final Cards cards;
  private final CardActivities activities;

  public ListCardActivity(Grants grants, Cards cards,
      CardActivities activities) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.activities = Objects.requireNonNull(activities, "activities");
  }

  public Uni<CardActivities.Results> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(BoardPermission.READ))
        .flatMap(granted -> CardLookup.require(cards, command.workspace(),
            command.card()))
        .flatMap(card -> activities.list(command.workspace(),
            new CardActivities.Listing(command.card(), command.cursor(),
                PAGE_SIZE)));
  }
}
