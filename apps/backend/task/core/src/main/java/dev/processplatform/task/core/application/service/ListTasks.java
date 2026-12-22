package dev.processplatform.task.core.application.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.task.core.domain.model.BoardId;
import dev.processplatform.task.core.domain.model.Caller;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.model.TaskState;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.Grants;
import dev.processplatform.task.core.domain.port.out.People;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * Lista as tarefas do workspace, ou só as de um quadro (a visão "Etapas"), num
 * estado ou em todos, em páginas, com a permissão {@code tasks:read}: só as
 * que quem pede vê, isto é, as que responde, ou todas para quem distribui as
 * tarefas ({@code tasks:assign}).
 *
 * <p>
 * NOTE: o filtro vale para cada página lida da porta, então a página pode vir
 * com menos de {@link #PAGE_SIZE} tarefas, até nenhuma, e ainda ter a
 * seguinte.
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
  private final Callers callers;
  private final Tasks tasks;

  public ListTasks(Grants grants, People people, Tasks tasks) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.callers = new Callers(people);
    this.tasks = Objects.requireNonNull(tasks, "tasks");
  }

  public Uni<Page> execute(Command command) {
    Objects.requireNonNull(command, "command");
    Tasks.Listing listing = new Tasks.Listing(command.state(), command.board(),
        command.cursor(), PAGE_SIZE);
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(TaskPermission.READ))
        .flatMap(granted -> tasks.list(command.workspace(), listing)
            .flatMap(found -> callers.seeing(granted, found.tasks())
                .map(caller -> visiblePage(found, caller))));
  }

  private static Page visiblePage(Tasks.Results found, Caller caller) {
    List<HumanTask> visible = new ArrayList<>();
    for (HumanTask task : found.tasks()) {
      if (task.isVisibleTo(caller)) {
        visible.add(task);
      }
    }
    return new Page(visible, found.nextCursor());
  }
}
