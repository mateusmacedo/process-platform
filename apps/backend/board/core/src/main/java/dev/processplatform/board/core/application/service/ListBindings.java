package dev.processplatform.board.core.application.service;

import java.util.Objects;

import dev.processplatform.board.core.domain.model.BoardBindings;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Os vínculos entre coluna e processo do quadro, cada um na versão em uso,
 * na ordem das chaves.
 */
public final class ListBindings {

  public record Command(WorkspaceId workspace, BoardId board) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Bindings bindings;

  public ListBindings(Grants grants, Boards boards, Bindings bindings) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.bindings = Objects.requireNonNull(bindings, "bindings");
  }

  public Uni<BoardBindings> execute(Command command) {
    Objects.requireNonNull(command, "command");
    WorkspaceId workspace = command.workspace();
    return grants.in(workspace)
        .invoke(granted -> granted.require(BoardPermission.READ))
        .flatMap(granted -> BoardLookup.require(boards, workspace,
            command.board()))
        .flatMap(board -> bindings.current(workspace, board.id()))
        .map(BoardBindings::new);
  }
}
