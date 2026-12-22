package dev.processplatform.board.core.application.service;

import java.util.Objects;

import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardCardTypes;
import dev.processplatform.board.core.domain.model.BoardColumns;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.CardTypes;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * O quadro com as colunas, na ordem da tela, e o catálogo de tipos de cartão,
 * na ordem em que os tipos foram criados.
 */
public final class ViewBoard {

  public record Command(WorkspaceId workspace, BoardId board) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
    }
  }

  public record View(Board board, BoardColumns columns,
      BoardCardTypes cardTypes) {

    public View {
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(columns, "columns");
      Objects.requireNonNull(cardTypes, "cardTypes");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Columns columns;
  private final CardTypes cardTypes;

  public ViewBoard(Grants grants, Boards boards, Columns columns,
      CardTypes cardTypes) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.columns = Objects.requireNonNull(columns, "columns");
    this.cardTypes = Objects.requireNonNull(cardTypes, "cardTypes");
  }

  public Uni<View> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(BoardPermission.READ))
        .flatMap(granted -> BoardLookup.require(boards, command.workspace(),
            command.board()))
        .flatMap(board -> Uni.combine().all()
            .unis(columns.of(command.workspace(), board.id()),
                cardTypes.of(command.workspace(), board.id()))
            .with((found, types) -> new View(board, new BoardColumns(found),
                new BoardCardTypes(types))));
  }
}
