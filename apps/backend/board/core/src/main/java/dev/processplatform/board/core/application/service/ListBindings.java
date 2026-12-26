package dev.processplatform.board.core.application.service;

import java.util.Objects;

import dev.processplatform.board.core.domain.model.BoardBindings;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Grants;
import dev.processplatform.board.core.domain.port.out.StartOccurrences;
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
  private final StartOccurrences occurrences;

  public ListBindings(Grants grants, Boards boards, Bindings bindings,
      StartOccurrences occurrences) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.bindings = Objects.requireNonNull(bindings, "bindings");
    this.occurrences = Objects.requireNonNull(occurrences, "occurrences");
  }

  public Uni<BindingsOverview> execute(Command command) {
    Objects.requireNonNull(command, "command");
    WorkspaceId workspace = command.workspace();
    return grants.in(workspace)
        .invoke(granted -> granted.require(BoardPermission.READ))
        .flatMap(granted -> BoardLookup.require(boards, workspace,
            command.board()))
        .flatMap(board -> overviewOf(workspace, board.id()));
  }

  private Uni<BindingsOverview> overviewOf(WorkspaceId workspace,
      BoardId board) {
    return Uni.combine().all()
        .unis(bindings.current(workspace, board).map(BoardBindings::new),
            occurrences.of(workspace, board))
        .with(BindingsOverview::new);
  }
}
