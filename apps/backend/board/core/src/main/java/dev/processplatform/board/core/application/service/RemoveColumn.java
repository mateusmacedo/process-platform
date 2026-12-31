package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardBindings;
import dev.processplatform.board.core.domain.model.BoardColumns;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Remove a coluna sem cartões, sobre a revisão que quem pede leu. A última
 * coluna do quadro, a coluna de conclusão e a coluna citada pela versão em uso
 * de um vínculo ({@code column_in_use}) não saem.
 */
public final class RemoveColumn {

  public static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  public record Command(WorkspaceId workspace, BoardId board, ColumnId column,
      Revision expected, CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(column, "column");
      Objects.requireNonNull(expected, "expected");
      Objects.requireNonNull(request, "request");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Columns columns;
  private final Bindings bindings;
  private final Clock clock;

  public RemoveColumn(Grants grants, Boards boards, Columns columns,
      Bindings bindings, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.columns = Objects.requireNonNull(columns, "columns");
    this.bindings = Objects.requireNonNull(bindings, "bindings");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Void> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .map(granted -> command.request().by(Actor.of(granted.person())))
        .flatMap(context -> BoardLookup
            .require(boards, command.workspace(), command.board())
            .flatMap(board -> bindings
                .generation(command.workspace(), board.id())
                .flatMap(read -> columns.of(command.workspace(), board.id())
                    .flatMap(found -> bindings
                        .current(command.workspace(), board.id())
                        .map(inUse -> removal(board, new BoardColumns(found),
                            new BoardBindings(inUse), command, context)))
                    .flatMap(removal -> columns.delete(command.workspace(),
                        removal, read, context)))));
  }

  private Change<Column> removal(Board board, BoardColumns all,
      BoardBindings inUse, Command command, CommandContext context) {
    Column read = all.require(command.column());
    read.revision().requireMatches(command.expected(), "A coluna");
    all.requireAnotherBesides(read.id());
    board.requireNotDone(read.id());
    inUse.requireUnused(read);
    Authorship by = new Authorship(command.workspace(), context.actor(),
        clock.instant());
    return read.remove(by);
  }
}
