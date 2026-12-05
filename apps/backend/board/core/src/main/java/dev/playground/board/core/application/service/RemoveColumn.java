package dev.playground.board.core.application.service;

import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardColumns;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.Columns;
import dev.playground.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;
import java.util.Objects;

/**
 * Remove a coluna sem cartões, sobre a revisão que quem pede leu. A última
 * coluna do quadro e a coluna de conclusão não saem.
 */
public final class RemoveColumn {

  public record Command(WorkspaceId workspace, BoardId board, ColumnId column,
      Revision expected) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(column, "column");
      Objects.requireNonNull(expected, "expected");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Columns columns;

  public RemoveColumn(Grants grants, Boards boards, Columns columns) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.columns = Objects.requireNonNull(columns, "columns");
  }

  public Uni<Void> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(BoardPermission.UPDATE))
        .flatMap(granted -> BoardLookup.require(boards, command.workspace(),
            command.board()))
        .flatMap(board -> columns.of(command.workspace(), board.id())
            .map(found -> removable(board, new BoardColumns(found),
                command)))
        .flatMap(column -> columns.delete(command.workspace(), column));
  }

  private static Column removable(Board board, BoardColumns all,
      Command command) {
    Column read = all.require(command.column());
    read.revision().requireMatches(command.expected(), "A coluna");
    read.requireRemovable();
    all.requireAnotherBesides(read.id());
    board.requireNotDone(read.id());
    return read;
  }
}
