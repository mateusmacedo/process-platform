package dev.processplatform.board.core.application.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardSearch;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Lista os cartões de uma coluna do quadro em páginas, na ordem da coluna, com
 * a busca opcional pelo título e pelo código. A coluna que não é do quadro dá
 * uma página vazia.
 */
public final class ListCards {

  public static final int PAGE_SIZE = 20;

  /** NOTE: {@code query} e {@code cursor} são {@code null} quando não vêm. */
  public record Command(WorkspaceId workspace, BoardId board, ColumnId column,
      String query, String cursor) {
    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(column, "column");
    }
  }

  /**
   * Uma página; {@code nextCursor} é nulo na última. Com busca, a página pode
   * vir com menos cartões, ou nenhum, e ainda ter a seguinte.
   */
  public record Page(List<CardView> cards, String nextCursor) {
    public Page {
      cards = List.copyOf(cards);
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Cards cards;

  public ListCards(Grants grants, Boards boards, Cards cards) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cards = Objects.requireNonNull(cards, "cards");
  }

  public Uni<Page> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(BoardPermission.READ))
        .flatMap(granted -> BoardLookup.require(boards, command.workspace(),
            command.board()))
        .flatMap(board -> cards
            .list(command.workspace(), listing(board, command))
            .map(found -> page(found, board)));
  }

  private static Cards.Listing listing(Board board, Command command) {
    CardSearch search = CardSearch.of(command.query(), board.codePrefix());
    return new Cards.Listing(board.id(), command.column(), search,
        command.cursor(), PAGE_SIZE);
  }

  private static Page page(Cards.Results found, Board board) {
    List<CardView> views = new ArrayList<>();
    for (Card card : found.cards()) {
      views.add(CardView.of(card, board));
    }
    return new Page(views, found.nextCursor());
  }
}
