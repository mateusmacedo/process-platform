package dev.playground.board.core.application.service;

import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;
import java.util.Objects;

/** Exclui o quadro sem cartões, sobre a revisão que quem pede leu. */
public final class DeleteBoard {

  public record Command(WorkspaceId workspace, BoardId board,
      Revision expected) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(expected, "expected");
    }
  }

  private final Grants grants;
  private final Boards boards;

  public DeleteBoard(Grants grants, Boards boards) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
  }

  public Uni<Void> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(BoardPermission.DELETE))
        .flatMap(granted -> BoardLookup.require(boards, command.workspace(),
            command.board()))
        .invoke(read -> read.revision().requireMatches(command.expected(),
            "O quadro"))
        .invoke(Board::requireRemovable)
        .flatMap(boards::delete);
  }
}
