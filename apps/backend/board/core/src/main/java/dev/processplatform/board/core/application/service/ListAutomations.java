package dev.processplatform.board.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Automations;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** Lista as automações de um quadro. */
public final class ListAutomations {

  public static final BoardPermission REQUIRED = BoardPermission.READ;

  private final Grants grants;
  private final Boards boards;
  private final Automations automations;

  public ListAutomations(Grants grants, Boards boards,
      Automations automations) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.automations = Objects.requireNonNull(automations, "automations");
  }

  public Uni<List<Automation>> execute(WorkspaceId workspace, BoardId board) {
    return grants.in(workspace)
        .invoke(granted -> granted.require(REQUIRED))
        .flatMap(granted -> BoardLookup.require(boards, workspace, board))
        .flatMap(found -> automations.of(workspace, found.id()));
  }
}
