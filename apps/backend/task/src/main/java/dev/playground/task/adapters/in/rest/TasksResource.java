package dev.playground.task.adapters.in.rest;

import dev.playground.rest.errors.ErrorResponse;
import dev.playground.task.core.TaskError;
import dev.playground.task.core.application.service.ListTasks;
import dev.playground.task.core.application.service.TaskTarget;
import dev.playground.task.core.application.service.ViewTask;
import dev.playground.task.core.domain.model.BoardId;
import dev.playground.task.core.domain.model.TaskId;
import dev.playground.task.core.domain.model.TaskState;
import dev.playground.task.core.domain.model.WorkspaceId;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.constraints.NotBlank;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.Optional;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;

/**
 * As tarefas humanas do workspace: a lista, por workspace ou por quadro (a
 * visão "Etapas"), e a tarefa. O {@code taskId} é o da ativação
 * ({@code <runId>.<activationId>}), com ponto.
 *
 * <p>
 * NOTE: parâmetro da lista vazio é o mesmo que ausente.
 */
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Tag(name = "Tasks Resource")
@Path("/v1/workspaces/{workspaceId}/tasks")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
public class TasksResource {

  private static final String UNKNOWN_STATE = "Estado de tarefa desconhecido."
      + " Use open, blocked, decided, superseded ou closed.";

  private final ListTasks listTasks;
  private final ViewTask viewTask;

  TasksResource(ListTasks listTasks, ViewTask viewTask) {
    this.listTasks = listTasks;
    this.viewTask = viewTask;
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
          schema = @Schema(enumeration = {"open", "blocked", "decided",
              "superseded", "closed"})) @RestQuery String state,
      @Parameter(description = "O quadro das tarefas; sem ele, o workspace"
          + " inteiro") @RestQuery String boardId,
      @Parameter(
          description = "O nextCursor da página anterior") @RestQuery String cursor) {
    return Uni.createFrom()
        .deferred(() -> listTasks.execute(new ListTasks.Command(
            new WorkspaceId(workspaceId), stateOf(state),
            given(boardId).map(BoardId::new), given(cursor).orElse(null))))
        .map(TasksResponse::of);
  }

  @APIResponse(responseCode = "200", description = "A tarefa",
      content = @Content(schema = @Schema(implementation = TaskResponse.class)))
  @APIResponse(responseCode = "404", description = "Tarefa não encontrada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  @Path("/{taskId}")
  public Uni<TaskResponse> view(@RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String taskId) {
    return viewTask
        .execute(new TaskTarget(new WorkspaceId(workspaceId),
            new TaskId(taskId)))
        .map(TaskResponse::of);
  }

  private static Optional<TaskState> stateOf(String state) {
    return given(state).map(named -> TaskState.of(named)
        .orElseThrow(() -> TaskError.invalidInput(UNKNOWN_STATE)));
  }

  private static Optional<String> given(String value) {
    if (value == null || value.isBlank()) {
      return Optional.empty();
    }
    return Optional.of(value);
  }
}
