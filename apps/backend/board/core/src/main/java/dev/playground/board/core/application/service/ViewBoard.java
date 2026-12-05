package dev.playground.board.core.application.service;

import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardColumns;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.Columns;
import dev.playground.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;
import java.util.Objects;

/** O quadro com as colunas, na ordem da tela. */
public final class ViewBoard {

  public record Command(WorkspaceId workspace, BoardId board) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
    }
  }

  public record View(Board board, BoardColumns columns) {

    public View {
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(columns, "columns");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Columns columns;

  public ViewBoard(Grants grants, Boards boards, Columns columns) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.columns = Objects.requireNonNull(columns, "columns");
  }

  public Uni<View> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(BoardPermission.READ))
        .flatMap(granted -> BoardLookup.require(boards, command.workspace(),
            command.board()))
        .flatMap(board -> columns.of(command.workspace(), board.id())
            .map(found -> new View(board, new BoardColumns(found))));
  }
}
