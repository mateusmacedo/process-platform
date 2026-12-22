package dev.processplatform.board.core.application.service;

import java.util.Objects;

import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Automations;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** Lê uma automação do quadro. */
public final class FindAutomation {

  public static final BoardPermission REQUIRED = BoardPermission.READ;

  private final Grants grants;
  private final Boards boards;
  private final Automations automations;

  public FindAutomation(Grants grants, Boards boards,
      Automations automations) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.automations = Objects.requireNonNull(automations, "automations");
  }

  public Uni<Automation> execute(WorkspaceId workspace, BoardId board,
      AutomationId id) {
    return grants.in(workspace)
        .invoke(granted -> granted.require(REQUIRED))
        .flatMap(granted -> BoardLookup.require(boards, workspace, board))
        .flatMap(found -> AutomationLookup.require(automations, workspace,
            found.id(), id));
  }
}
