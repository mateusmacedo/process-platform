package dev.processplatform.task.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;

import dev.processplatform.rest.errors.ErrorResponse;
import dev.processplatform.task.core.application.service.AssignTask;
import dev.processplatform.task.core.application.service.TaskTarget;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * Quem distribui as tarefas ({@code tasks:assign}) troca o responsável e solta
 * a tarefa de quem a tinha assumido. A pessoa escolhida precisa participar do
 * workspace; o papel não é conferido. Responde com a tarefa como ficou.
 */
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404", description = "Tarefa não encontrada",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Tag(name = "Tasks Resource")
@Path("/v1/workspaces/{workspaceId}/tasks/{taskId}/assignments")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class TaskAssignmentsResource {

  private final AssignTask assignTask;
  private final Commands commands;

  TaskAssignmentsResource(AssignTask assignTask, Commands commands) {
    this.assignTask = assignTask;
    this.commands = commands;
  }

  @APIResponse(responseCode = "200", description = "A tarefa reatribuída",
      content = @Content(schema = @Schema(implementation = TaskResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Entrada inválida ou Idempotency-Key ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "A tarefa já fechou, foi superada ou venceu"
          + " (task_closed, task_superseded, task_expired), a chave de"
          + " idempotência foi usada em outro pedido"
          + " (idempotency_key_reused) ou outro pedido mudava a tarefa ao"
          + " mesmo tempo (conflict)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "422",
      description = "A pessoa escolhida não participa do workspace"
          + " (assignee_not_member)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  public Uni<TaskResponse> assign(@RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String taskId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid AssignmentRequest request) {
    WorkspaceId workspace = new WorkspaceId(workspaceId);
    TaskId task = new TaskId(taskId);
    return commands.run(workspace, AssignTask.REQUIRED, task,
        idempotencyKey, command -> assignTask
            .execute(new AssignTask.Command(new TaskTarget(workspace, task),
                request.toAssignee(), command))
            .map(TaskResponse::of),
        receipt -> Uni.createFrom().item(TaskResponse.of(receipt.result())));
  }
}
