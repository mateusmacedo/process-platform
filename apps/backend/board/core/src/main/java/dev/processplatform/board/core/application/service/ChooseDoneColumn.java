package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardColumns;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Escolhe a coluna de conclusão do quadro, que precisa ser dele e não ter
 * limite de cartões.
 */
public final class ChooseDoneColumn {

  public static final BoardPermission REQUIRED = BoardPolicy.REQUIRED;

  public record Command(BoardTarget target, ColumnId column) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(column, "column");
    }
  }

  private final BoardPolicy policy;
  private final Columns columns;

  public ChooseDoneColumn(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    this.policy = new BoardPolicy(grants, boards, clock);
    this.columns = Objects.requireNonNull(columns, "columns");
  }

  public Uni<Board> execute(Command command) {
    return policy.apply(command.target(),
        (read, by) -> columns.of(read.workspace(), read.id())
            .invoke(found -> new BoardColumns(found)
                .requireDoneCandidate(command.column()))
            .map(found -> read.chooseDoneColumn(command.column(), by)));
  }
}
