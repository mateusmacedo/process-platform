package dev.playground.board.core.application.service;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardColumns;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.Cards;
import dev.playground.board.core.domain.port.out.Columns;
import dev.playground.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Cria o cartão no fim da coluna, com o número seguinte do quadro. A coluna
 * travada e a de limite rígido cheia recusam o cartão; a de limite flexível
 * aceita.
 *
 * <p>
 * NOTE: quando outro pedido muda o quadro ou a coluna entre a leitura e a
 * gravação, a gravação não acontece, e o caso de uso lê de novo e tenta outra
 * vez, até {@link #ATTEMPTS} vezes; depois disso, responde {@code conflict}.
 */
public final class CreateCard {

  static final int ATTEMPTS = 3;

  private static final String BUSY = "O quadro recebeu outras mudanças ao"
      + " mesmo tempo. Tente criar o cartão de novo.";

  /** NOTE: {@code description} nula ou em branco deixa o cartão sem ela. */
  public record Command(WorkspaceId workspace, BoardId board, ColumnId column,
      String title, String description) {
    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(column, "column");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Columns columns;
  private final Cards cards;
  private final Supplier<CardId> ids;

  public CreateCard(Grants grants, Boards boards, Columns columns, Cards cards,
      Supplier<CardId> ids) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.columns = Objects.requireNonNull(columns, "columns");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  public Uni<CardView> execute(Command command) {
    CardId id = ids.get();
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(BoardPermission.UPDATE))
        .flatMap(granted -> Uni.createFrom()
            .deferred(() -> attempt(command, id)).onFailure(CreateCard::isStale)
            .retry().atMost(ATTEMPTS - 1L).onFailure(CreateCard::isStale)
            .transform(stale -> BoardError.conflict(BUSY)));
  }

  private Uni<CardView> attempt(Command command, CardId id) {
    return BoardLookup.require(boards, command.workspace(), command.board())
        .flatMap(board -> columns.of(command.workspace(), board.id())
            .map(found -> placed(board, new BoardColumns(found), command, id)))
        .flatMap(creation -> cards.create(creation)
            .map(card -> CardView.of(card, creation.board())));
  }

  private static Cards.NewCard placed(Board board, BoardColumns columns,
      Command command, CardId id) {
    Column column = columns.find(command.column())
        .orElseThrow(() -> BoardError
            .invalidInput("A coluna do cartão precisa ser deste quadro"));
    Column.Appended appended = column.append();
    Board.NumberedCard numbered = board.numberNextCard();
    Card card = Card
        .create(id, board.id(), column.id(), numbered.number(),
            appended.position(), command.title())
        .withDescription(command.description());
    Column admitted = appended.column().admit().column();
    return new Cards.NewCard(numbered.board(), admitted, card);
  }

  private static boolean isStale(Throwable failure) {
    return failure instanceof BoardError error
        && error.code() == BoardError.Code.PRECONDITION_FAILED;
  }
}
