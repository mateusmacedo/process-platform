package dev.playground.board.core.application.service;

import dev.playground.board.core.domain.model.BoardColumns;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.Columns;
import dev.playground.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;
import java.util.Objects;
import java.util.function.Supplier;

/** Acrescenta a coluna no fim do quadro. */
public final class AddColumn {

  public record Command(WorkspaceId workspace, BoardId board, String name) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Columns columns;
  private final Supplier<ColumnId> ids;

  public AddColumn(Grants grants, Boards boards, Columns columns,
      Supplier<ColumnId> ids) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.columns = Objects.requireNonNull(columns, "columns");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  public Uni<Column> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(BoardPermission.UPDATE))
        .flatMap(granted -> BoardLookup.require(boards, command.workspace(),
            command.board()))
        .flatMap(board -> columns.of(command.workspace(), board.id()))
        .map(found -> Column.create(ids.get(), command.board(),
            command.name(), new BoardColumns(found).end()))
        .flatMap(column -> columns.create(command.workspace(), column));
  }
}
