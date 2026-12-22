package dev.processplatform.board.core.application.service;

import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.AutomationExecutions;
import dev.processplatform.board.core.domain.port.out.AutomationExecutions.Page;
import dev.processplatform.board.core.domain.port.out.Automations;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Lista uma página do histórico de execuções de uma automação do quadro, pela
 * permissão de leitura do quadro (ADR 0047). A página segue o cursor que a
 * anterior devolveu.
 */
public final class ListAutomationExecutions {

  public static final BoardPermission REQUIRED = BoardPermission.READ;
  public static final int PAGE_SIZE = 50;

  public record Command(WorkspaceId workspace, BoardId board,
      AutomationId automation, Optional<String> cursor) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(automation, "automation");
      Objects.requireNonNull(cursor, "cursor");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Automations automations;
  private final AutomationExecutions executions;

  public ListAutomationExecutions(Grants grants, Boards boards,
      Automations automations, AutomationExecutions executions) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.automations = Objects.requireNonNull(automations, "automations");
    this.executions = Objects.requireNonNull(executions, "executions");
  }

  public Uni<Page> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .flatMap(granted -> BoardLookup.require(boards, command.workspace(),
            command.board()))
        .flatMap(board -> AutomationLookup.require(automations,
            command.workspace(), board.id(), command.automation())
            .flatMap(found -> executions.of(command.workspace(), board.id(),
                found.id(), command.cursor().orElse(null), PAGE_SIZE)));
  }
}
