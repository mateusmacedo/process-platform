package dev.processplatform.task.adapters.in.rest;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.task.core.application.service.FindEligibleTasks;
import dev.processplatform.task.core.application.service.ListTasks;
import dev.processplatform.task.core.application.service.ViewTask;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.HttpHeaders;

/**
 * NOTE: toda resposta com tarefa passa por aqui, que junta a cada uma se quem
 * pede responde por ela ({@code eligible}), inclusive na resposta repetida pela
 * mesma chave de idempotência: a pessoa pode ter ganhado ou perdido um papel ou
 * um agrupamento depois da gravação.
 */
@ApplicationScoped
public class TaskReplies {

  private final FindEligibleTasks findEligibleTasks;

  TaskReplies(FindEligibleTasks findEligibleTasks) {
    this.findEligibleTasks = findEligibleTasks;
  }

  Uni<RestResponse<TaskResponse>> task(HumanTask task) {
    return eligibleAmong(task.workspace(), List.of(task))
        .map(eligible -> tagged(
            TaskResponse.of(task, eligible.contains(task.id()))));
  }

  /** A tarefa com os dados do processo que ela mostra. */
  Uni<RestResponse<TaskResponse>> detail(ViewTask.Viewed viewed) {
    HumanTask task = viewed.task();
    return eligibleAmong(task.workspace(), List.of(task))
        .map(eligible -> tagged(TaskResponse.of(task,
            eligible.contains(task.id()), viewed.data())));
  }

  private static RestResponse<TaskResponse> tagged(TaskResponse task) {
    return RestResponse.ResponseBuilder.ok(task)
        .header(HttpHeaders.ETAG, IfMatch.toEtag(task.revision())).build();
  }

  Uni<TasksResponse> page(WorkspaceId workspace, ListTasks.Page page) {
    return eligibleAmong(workspace, page.tasks())
        .map(eligible -> pageOf(page, eligible));
  }

  private Uni<Set<TaskId>> eligibleAmong(WorkspaceId workspace,
      List<HumanTask> tasks) {
    return findEligibleTasks
        .execute(new FindEligibleTasks.Command(workspace, tasks));
  }

  private static TasksResponse pageOf(ListTasks.Page page,
      Set<TaskId> eligible) {
    List<TaskResponse> items = new ArrayList<>();
    for (HumanTask task : page.tasks()) {
      items.add(TaskResponse.of(task, eligible.contains(task.id())));
    }
    return new TasksResponse(items, page.nextCursor());
  }
}
