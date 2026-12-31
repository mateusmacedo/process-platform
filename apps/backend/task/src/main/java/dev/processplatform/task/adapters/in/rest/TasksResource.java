package dev.processplatform.task.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.jboss.resteasy.reactive.RestResponse;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;

import dev.processplatform.rest.errors.ErrorResponse;
import dev.processplatform.task.core.application.service.ListTasks;
import dev.processplatform.task.core.application.service.TaskTarget;
import dev.processplatform.task.core.application.service.ViewTask;
import dev.processplatform.task.core.domain.model.BoardId;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.constraints.NotBlank;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * As tarefas humanas do workspace que a pessoa vê (as que responde, ou todas
 * para quem tem {@code tasks:assign}): a lista, por workspace ou por quadro (a
 * visão "Etapas"), e a tarefa. O {@code taskId} é o da ativação
 * ({@code <runId>.<activationId>}), com ponto.
 *
 * <p>
 * NOTE: parâmetro da lista vazio é o mesmo que ausente. A lista é filtrada
 * página a página, então uma página pode vir com menos tarefas, até nenhuma, e
 * ainda ter a seguinte.
 */
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Tag(name = "Tasks Resource")
@Path("/v1/workspaces/{workspaceId}/tasks")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class TasksResource {

  private final ListTasks listTasks;
  private final ViewTask viewTask;
  private final TaskReplies replies;

  TasksResource(ListTasks listTasks, ViewTask viewTask, TaskReplies replies) {
    this.listTasks = listTasks;
    this.viewTask = viewTask;
    this.replies = replies;
  }

  @APIResponse(responseCode = "200",
      description = "Uma página das tarefas, pelo estado e, dentro dele, da"
          + " aberta há mais tempo para a mais nova",
      content = @Content(
          schema = @Schema(implementation = TasksResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Estado desconhecido ou cursor de outra lista",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  public Uni<TasksResponse> list(@RestPath @NotBlank String workspaceId,
      @Parameter(description = "O estado das tarefas; sem ele, todos",
          schema = @Schema(enumeration = {"open",
              "blocked", "decided",
              "superseded", "closed",
              "expired"})) @RestQuery String state,
      @Parameter(description = "O quadro das tarefas; sem ele, o workspace"
          + " inteiro") @RestQuery String boardId,
      @Parameter(
          description = "O nextCursor da página anterior") @RestQuery String cursor) {
    WorkspaceId workspace = new WorkspaceId(workspaceId);
    return Uni.createFrom()
        .deferred(() -> listTasks.execute(new ListTasks.Command(workspace,
            ListQuery.stateOf(state),
            ListQuery.given(boardId).map(BoardId::new),
            ListQuery.given(cursor).orElse(null))))
        .flatMap(page -> replies.page(workspace, page));
  }

  @APIResponse(responseCode = "200",
      description = "A tarefa, com os dados do processo quando ela abriu",
      headers = @Header(name = "ETag",
          description = "A revisão da tarefa, entre aspas, que volta no If-Match",
          schema = @Schema(type = SchemaType.STRING)),
      content = @Content(schema = @Schema(implementation = TaskResponse.class)))
  @APIResponse(responseCode = "404",
      description = "Tarefa não encontrada ou que a pessoa não vê",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  @Path("/{taskId}")
  public Uni<RestResponse<TaskResponse>> view(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String taskId) {
    return viewTask
        .execute(new TaskTarget(new WorkspaceId(workspaceId),
            new TaskId(taskId)))
        .flatMap(replies::detail);
  }
}
