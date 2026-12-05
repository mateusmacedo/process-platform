package dev.playground.board.core.application.service;

import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardColumns;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WipLimit;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.Columns;
import dev.playground.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;
import java.util.Objects;
import java.util.Optional;

/**
 * Muda o nome, o lugar, o limite, a visibilidade ou a trava da coluna, sobre a
 * revisão que quem pede leu; o que vem vazio fica como está.
 */
public final class ConfigureColumn {

  /**
   * NOTE: {@code index} conta as colunas sem a que muda de lugar.
   * {@code wip} vazio mantém o limite; com um vazio dentro, tira o limite.
   */
  public record Command(WorkspaceId workspace, BoardId board, ColumnId column,
      Revision expected, Optional<String> name, Optional<Integer> index,
      Optional<Optional<WipLimit>> wip, Optional<Boolean> hidden,
      Optional<Boolean> locked) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(column, "column");
      Objects.requireNonNull(expected, "expected");
      Objects.requireNonNull(name, "name");
      Objects.requireNonNull(index, "index");
      Objects.requireNonNull(wip, "wip");
      Objects.requireNonNull(hidden, "hidden");
      Objects.requireNonNull(locked, "locked");
    }
  }

  private record Context(Board board, BoardColumns columns) {
  }

  private final Grants grants;
  private final Boards boards;
  private final Columns columns;

  public ConfigureColumn(Grants grants, Boards boards, Columns columns) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.columns = Objects.requireNonNull(columns, "columns");
  }

  public Uni<Column> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(BoardPermission.UPDATE))
        .flatMap(granted -> BoardLookup.require(boards, command.workspace(),
            command.board()))
        .flatMap(board -> columns.of(command.workspace(), board.id())
            .map(found -> new Context(board, new BoardColumns(found))))
        .flatMap(context -> configure(context, command));
  }

  private Uni<Column> configure(Context context, Command command) {
    Column read = context.columns().require(command.column());
    read.revision().requireMatches(command.expected(), "A coluna");
    Column changed = changed(read, context, command);
    if (changed.equals(read)) {
      return Uni.createFrom().item(read);
    }
    return columns.save(command.workspace(), changed);
  }

  private static Column changed(Column read, Context context,
      Command command) {
    Column column = read;
    if (command.name().isPresent()) {
      column = column.renamed(command.name().get());
    }
    if (command.index().isPresent()) {
      column = column.movedTo(
          context.columns().at(read.id(), command.index().get()));
    }
    if (command.wip().isPresent()) {
      Optional<WipLimit> wip = command.wip().get();
      context.board().requireLimitAllowed(read.id(), wip);
      column = column.withWip(wip);
    }
    if (command.hidden().isPresent()) {
      boolean hiding = command.hidden().get() && !read.hidden();
      if (hiding) {
        context.columns().requireVisibleBesides(read.id());
      }
      column = column.withHidden(command.hidden().get());
    }
    if (command.locked().isPresent()) {
      column = column.withLocked(command.locked().get());
    }
    return column;
  }
}
