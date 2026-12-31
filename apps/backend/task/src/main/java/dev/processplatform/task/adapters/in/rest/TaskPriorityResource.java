package dev.processplatform.task.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.jboss.resteasy.reactive.RestResponse;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;

import dev.processplatform.rest.errors.ErrorResponse;
import dev.processplatform.task.core.application.service.ChangeTaskPriority;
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
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * Quem distribui as tarefas ({@code tasks:assign}) troca a prioridade da
 * tarefa. Responde com a tarefa como ficou.
 */
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404", description = "Tarefa não encontrada",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Tag(name = "Tasks Resource")
@Path("/v1/workspaces/{workspaceId}/tasks/{taskId}/priority")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class TaskPriorityResource {

  private final ChangeTaskPriority changeTaskPriority;
  private final Commands commands;
  private final TaskReplies replies;

  TaskPriorityResource(ChangeTaskPriority changeTaskPriority,
      Commands commands, TaskReplies replies) {
    this.changeTaskPriority = changeTaskPriority;
    this.commands = commands;
    this.replies = replies;
  }

  @APIResponse(responseCode = "200",
      description = "A tarefa com a prioridade nova",
      headers = @Header(name = "ETag",
          description = "A revisão da tarefa, entre aspas, que volta no If-Match",
          schema = @Schema(type = SchemaType.STRING)),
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
  @APIResponse(responseCode = "412",
      description = "A tarefa mudou desde a leitura do If-Match"
          + " (precondition_failed)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "428",
      description = "Falta o If-Match (precondition_required)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PUT
  public Uni<RestResponse<TaskResponse>> prioritize(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String taskId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @RestHeader(IfMatch.HEADER) String ifMatch,
      @NotNull @Valid PriorityRequest request) {
    WorkspaceId workspace = new WorkspaceId(workspaceId);
    TaskId task = new TaskId(taskId);
    return commands.run(workspace, ChangeTaskPriority.REQUIRED, task,
        idempotencyKey, command -> changeTaskPriority
            .execute(new ChangeTaskPriority.Command(
                new TaskTarget(workspace, task), request.toPriority(),
                IfMatch.revision(ifMatch), command))
            .flatMap(replies::task),
        receipt -> replies.task(receipt.result()));
  }
}
