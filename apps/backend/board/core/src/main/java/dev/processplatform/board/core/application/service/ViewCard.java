package dev.processplatform.board.core.application.service;

import java.util.Objects;

import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** O cartão, com o código pelo prefixo atual do quadro. */
public final class ViewCard {

  public record Command(WorkspaceId workspace, CardId card) {
    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(card, "card");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Cards cards;

  public ViewCard(Grants grants, Boards boards, Cards cards) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cards = Objects.requireNonNull(cards, "cards");
  }

  public Uni<CardView> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(BoardPermission.READ))
        .flatMap(granted -> CardLookup.require(cards, command.workspace(),
            command.card()))
        .flatMap(card -> BoardLookup
            .require(boards, command.workspace(), card.board())
            .map(board -> CardView.of(card, board)));
  }
}
