package dev.processplatform.board.core.application.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Lista o arquivo do quadro em páginas, do arquivamento mais recente ao mais
 * antigo: só os cartões que foram arquivados, e não os descendentes que
 * saíram com eles, que voltam na restauração de cada um.
 */
public final class ListArchivedCards {

  /** NOTE: {@code cursor} é {@code null} quando não vem. */
  public record Command(WorkspaceId workspace, BoardId board, String cursor) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Cards cards;

  public ListArchivedCards(Grants grants, Boards boards, Cards cards) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cards = Objects.requireNonNull(cards, "cards");
  }

  public Uni<ListCards.Page> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(BoardPermission.READ))
        .flatMap(granted -> BoardLookup.require(boards, command.workspace(),
            command.board()))
        .flatMap(board -> cards
            .archived(command.workspace(),
                new Cards.ArchiveListing(board.id(), command.cursor(),
                    ListCards.PAGE_SIZE))
            .map(found -> page(found, board)));
  }

  private static ListCards.Page page(Cards.Results found, Board board) {
    List<CardView> views = new ArrayList<>();
    for (Card card : found.cards()) {
      views.add(CardView.of(card, board));
    }
    return new ListCards.Page(views, found.nextCursor());
  }
}
