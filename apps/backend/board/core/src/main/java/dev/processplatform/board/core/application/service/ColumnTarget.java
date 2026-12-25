package dev.processplatform.board.core.application.service;

import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteSubject;

/**
 * A coluna a que um comando se aplica e o pedido de escrita.
 *
 * <p>
 * NOTE: {@code expected} é a revisão da coluna que quem pede leu, quando a
 * mandou; sem ela, o comando vale sobre a revisão que encontrar.
 */
public record ColumnTarget(WorkspaceId workspace, BoardId board,
    ColumnId column, Optional<Revision> expected, CommandRequest request) {

  public ColumnTarget {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(column, "column");
    Objects.requireNonNull(expected, "expected");
    Objects.requireNonNull(request, "request");
  }

  /** A gravação do pedido, para contar a disputa dela. */
  WriteSubject subject(CommandContext context) {
    return WriteSubject.ofBoard(workspace, board).within(context);
  }
}
