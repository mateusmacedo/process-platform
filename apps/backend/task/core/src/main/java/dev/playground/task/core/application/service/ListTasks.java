package dev.playground.task.core.application.service;

import dev.playground.task.core.domain.model.BoardId;
import dev.playground.task.core.domain.model.HumanTask;
import dev.playground.task.core.domain.model.TaskPermission;
import dev.playground.task.core.domain.model.TaskState;
import dev.playground.task.core.domain.model.WorkspaceId;
import dev.playground.task.core.domain.port.out.Grants;
import dev.playground.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Lista as tarefas do workspace, ou só as de um quadro (a visão "Etapas"), num
 * estado ou em todos, em páginas, com a permissão {@code tasks:read}.
 */
public final class ListTasks {

  public static final int PAGE_SIZE = 20;

  /** NOTE: {@code cursor} é {@code null} na primeira página. */
  public record Command(WorkspaceId workspace, Optional<TaskState> state,
      Optional<BoardId> board, String cursor) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(state, "state");
      Objects.requireNonNull(board, "board");
    }
  }

  /** Uma página; {@code nextCursor} é nulo na última. */
  public record Page(List<HumanTask> tasks, String nextCursor) {

    public Page {
      tasks = List.copyOf(tasks);
    }
  }

  private final Grants grants;
  private final Tasks tasks;

  public ListTasks(Grants grants, Tasks tasks) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.tasks = Objects.requireNonNull(tasks, "tasks");
  }

  public Uni<Page> execute(Command command) {
    Objects.requireNonNull(command, "command");
    Tasks.Listing listing = new Tasks.Listing(command.state(), command.board(),
        command.cursor(), PAGE_SIZE);
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(TaskPermission.READ))
        .flatMap(granted -> tasks.list(command.workspace(), listing))
        .map(found -> new Page(found.tasks(), found.nextCursor()));
  }
}
