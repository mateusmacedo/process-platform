package dev.playground.board.core.application.service;

import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.CommandRequest;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WorkspaceId;
import java.util.Objects;
import java.util.Optional;

/**
 * O quadro a que um comando se aplica e o pedido de escrita.
 *
 * <p>
 * NOTE: {@code expected} é a revisão que quem pede leu, quando a mandou; sem
 * ela, o comando vale sobre a revisão que encontrar.
 */
public record BoardTarget(WorkspaceId workspace, BoardId board,
    Optional<Revision> expected, CommandRequest request) {

  public BoardTarget {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(expected, "expected");
    Objects.requireNonNull(request, "request");
  }
}
