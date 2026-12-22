package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Muda o nome da coluna, sobre a revisão que quem pede leu; sem nome, ou com o
 * mesmo, nada é gravado.
 */
public final class EditColumn {

  public static final BoardPermission REQUIRED = ColumnPolicy.REQUIRED;

  public record Command(WorkspaceId workspace, BoardId board, ColumnId column,
      Revision expected, Optional<String> name, CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(column, "column");
      Objects.requireNonNull(expected, "expected");
      Objects.requireNonNull(name, "name");
      Objects.requireNonNull(request, "request");
    }
  }

  private final ColumnPolicy policy;

  public EditColumn(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    this.policy = new ColumnPolicy(grants, boards, columns, clock);
  }

  public Uni<Column> execute(Command command) {
    ColumnTarget target = new ColumnTarget(command.workspace(),
        command.board(), command.column(), Optional.of(command.expected()),
        command.request());
    return policy.apply(target, (read, by) -> {
      if (command.name().isEmpty()) {
        return Change.none(read.column());
      }
      return read.column().rename(command.name().get(), by);
    });
  }
}
