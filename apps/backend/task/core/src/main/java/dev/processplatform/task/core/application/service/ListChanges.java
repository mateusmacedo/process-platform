package dev.processplatform.task.core.application.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.task.core.domain.model.Caller;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.ResourceChange;
import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.TaskFact.TaskAssigned;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.model.WorkspaceGrants;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.Changes;
import dev.processplatform.task.core.domain.port.out.FormerCandidates;
import dev.processplatform.task.core.domain.port.out.Grants;
import dev.processplatform.task.core.domain.port.out.HiddenChanges;
import dev.processplatform.task.core.domain.port.out.People;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * Lê o registro de mudanças do workspace com a permissão
 * {@code tasks:read} (ADR 0045): a página que a porta {@link Changes} responde
 * para o cursor. O cursor, a página, a margem e a retenção são regras do
 * registro, que o adaptador da porta aplica.
 *
 * <p>
 * NOTE: só saem as mudanças das tarefas que quem pede pode ver
 * ({@link HumanTask#isVisibleTo}); o cursor é o do registro inteiro, mesmo com
 * a página filtrada vazia, para o tempo real não ter lacuna.
 *
 * <p>
 * WHY: quem distribui as tarefas vê todas, então a página dele sai inteira, sem
 * ler tarefa nenhuma.
 */
public final class ListChanges {

  /**
   * WHY: a página tem até 100 mudanças; o limite evita abrir todas as leituras
   * de tarefa de uma vez.
   */
  private static final int TASK_LOOKUPS = 8;

  /** NOTE: {@code after} vazio pede a posição atual. */
  public record Command(WorkspaceId workspace, Optional<String> after) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(after, "after");
    }
  }

  private final Grants grants;
  private final Changes changes;
  private final Tasks tasks;
  private final Callers callers;
  private final FormerCandidates formerCandidates;
  private final HiddenChanges hiddenChanges;

  public ListChanges(Grants grants, Changes changes, Tasks tasks,
      People people, FormerCandidates formerCandidates,
      HiddenChanges hiddenChanges) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.changes = Objects.requireNonNull(changes, "changes");
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.callers = new Callers(people);
    this.formerCandidates = Objects.requireNonNull(formerCandidates,
        "formerCandidates");
    this.hiddenChanges = Objects.requireNonNull(hiddenChanges,
        "hiddenChanges");
  }

  public Uni<Changes.Page> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(TaskPermission.READ))
        .flatMap(granted -> changes
            .after(command.workspace(), command.after())
            .flatMap(page -> visiblePage(granted, page)));
  }

  private Uni<Changes.Page> visiblePage(WorkspaceGrants granted,
      Changes.Page page) {
    if (page.changes().isEmpty() || Caller.of(granted).assigns()) {
      return Uni.createFrom().item(page);
    }
    return tasksOf(granted.workspace(), page)
        .flatMap(found -> callers.seeing(granted, found)
            .map(caller -> idsVisibleTo(caller, found)))
        .flatMap(visible -> farewells(granted, page, visible)
            .map(farewells -> filtered(granted.workspace(), page, visible,
                farewells)));
  }

  private Uni<List<HumanTask>> tasksOf(WorkspaceId workspace,
      Changes.Page page) {
    Set<String> ids = new LinkedHashSet<>();
    for (ResourceChange change : page.changes()) {
      ids.add(change.resourceId());
    }
    List<Uni<Optional<HumanTask>>> lookups = new ArrayList<>();
    for (String id : ids) {
      lookups.add(tasks.find(workspace, new TaskId(id))
          .map(Optional::ofNullable));
    }
    return Uni.join().all(lookups).usingConcurrencyOf(TASK_LOOKUPS)
        .andFailFast().map(ListChanges::present);
  }

  private static List<HumanTask> present(List<Optional<HumanTask>> found) {
    List<HumanTask> present = new ArrayList<>();
    for (Optional<HumanTask> task : found) {
      task.ifPresent(present::add);
    }
    return present;
  }

  private static Set<String> idsVisibleTo(Caller caller,
      List<HumanTask> found) {
    Set<String> visible = new LinkedHashSet<>();
    for (HumanTask task : found) {
      if (task.isVisibleTo(caller)) {
        visible.add(task.id().value());
      }
    }
    return visible;
  }

  /**
   * As reatribuições que tiraram a tarefa de quem pede.
   *
   * <p>
   * WHY: quem deixa de ver a tarefa precisa saber da troca, senão a tela
   * aberta fica com ela para sempre. É o último aviso: as mudanças seguintes
   * da tarefa já ficam de fora.
   */
  private Uni<Set<ResourceChange>> farewells(WorkspaceGrants granted,
      Changes.Page page, Set<String> visible) {
    List<Uni<Reassignment>> lookups = new ArrayList<>();
    for (ResourceChange change : page.changes()) {
      boolean reassigned = TaskAssigned.ASSIGNED.equals(change.type());
      if (reassigned && !visible.contains(change.resourceId())) {
        lookups.add(formerCandidates
            .until(granted.workspace(), new TaskId(change.resourceId()),
                change.occurredAt())
            .map(former -> new Reassignment(change, former)));
      }
    }
    if (lookups.isEmpty()) {
      return Uni.createFrom().item(Set.of());
    }
    return Uni.join().all(lookups).usingConcurrencyOf(TASK_LOOKUPS)
        .andFailFast()
        .flatMap(reassignments -> callers
            .among(granted, candidatesOf(reassignments))
            .map(caller -> takenFrom(caller, reassignments)));
  }

  private static List<TaskCandidates> candidatesOf(
      List<Reassignment> reassignments) {
    List<TaskCandidates> former = new ArrayList<>();
    for (Reassignment reassignment : reassignments) {
      former.add(reassignment.former());
    }
    return former;
  }

  private static Set<ResourceChange> takenFrom(Caller caller,
      List<Reassignment> reassignments) {
    Set<ResourceChange> taken = new LinkedHashSet<>();
    for (Reassignment reassignment : reassignments) {
      if (reassignment.former().admit(caller)) {
        taken.add(reassignment.change());
      }
    }
    return taken;
  }

  private Changes.Page filtered(WorkspaceId workspace, Changes.Page page,
      Set<String> visibleIds, Set<ResourceChange> farewells) {
    List<ResourceChange> delivered = new ArrayList<>();
    for (ResourceChange change : page.changes()) {
      if (visibleIds.contains(change.resourceId())
          || farewells.contains(change)) {
        delivered.add(change);
      }
    }
    int hidden = page.changes().size() - delivered.size();
    if (hidden == 0) {
      return page;
    }
    hiddenChanges.hidden(workspace, hidden);
    return new Changes.Page(delivered, page.cursor(), page.hasMore());
  }

  private record Reassignment(ResourceChange change, TaskCandidates former) {
  }
}
