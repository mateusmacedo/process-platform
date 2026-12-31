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
import dev.processplatform.task.core.application.service.ClaimTask;
import dev.processplatform.task.core.application.service.ReleaseTask;
import dev.processplatform.task.core.application.service.TaskTarget;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * A pessoa assume a tarefa por que responde e a devolve. Assumir de novo a
 * que já é dela, ou devolver a que ninguém assumiu, não muda nada; de duas
 * pessoas assumindo ao mesmo tempo, uma vence e a outra recebe
 * {@code 409 task_already_claimed}. As duas rotas respondem com a tarefa como
 * ficou.
 */
@APIResponse(responseCode = "400",
    description = "Idempotency-Key ausente ou fora do formato",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404", description = "Tarefa não encontrada",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Tag(name = "Tasks Resource")
@Path("/v1/workspaces/{workspaceId}/tasks/{taskId}/claims")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class TaskClaimsResource {

  private final ClaimTask claimTask;
  private final ReleaseTask releaseTask;
  private final Commands commands;
  private final TaskReplies replies;

  TaskClaimsResource(ClaimTask claimTask, ReleaseTask releaseTask,
      Commands commands, TaskReplies replies) {
    this.claimTask = claimTask;
    this.releaseTask = releaseTask;
    this.commands = commands;
    this.replies = replies;
  }

  @APIResponse(responseCode = "200", description = "A tarefa assumida",
      headers = @Header(name = "ETag",
          description = "A revisão da tarefa, entre aspas, que volta no If-Match",
          schema = @Schema(type = SchemaType.STRING)),
      content = @Content(schema = @Schema(implementation = TaskResponse.class)))
  @APIResponse(responseCode = "403",
      description = "Sem a permissão tasks:complete (forbidden) ou sem"
          + " responder pela tarefa (not_eligible)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Outra pessoa já assumiu (task_already_claimed), o prazo"
          + " venceu (task_expired), a etapa foi resolvida sem a tarefa"
          + " (task_superseded), a tarefa já foi decidida ou fechada"
          + " (task_closed), a chave de idempotência foi usada em outro"
          + " pedido (idempotency_key_reused) ou outro pedido mudava a"
          + " tarefa ao mesmo tempo (conflict)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  public Uni<RestResponse<TaskResponse>> claim(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String taskId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    WorkspaceId workspace = new WorkspaceId(workspaceId);
    TaskId task = new TaskId(taskId);
    return commands.run(workspace, ClaimTask.REQUIRED, task,
        idempotencyKey, command -> claimTask
            .execute(new ClaimTask.Command(new TaskTarget(workspace, task),
                command))
            .flatMap(replies::task),
        receipt -> replies.task(receipt.result()));
  }

  @APIResponse(responseCode = "200", description = "A tarefa devolvida",
      headers = @Header(name = "ETag",
          description = "A revisão da tarefa, entre aspas, que volta no If-Match",
          schema = @Schema(type = SchemaType.STRING)),
      content = @Content(schema = @Schema(implementation = TaskResponse.class)))
  @APIResponse(responseCode = "403",
      description = "Sem a permissão tasks:complete (forbidden) ou a tarefa"
          + " assumida por outra pessoa (not_assignee)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "A tarefa já foi decidida, fechada, superada ou vencida"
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
  @DELETE
  @Path("/current")
  public Uni<RestResponse<TaskResponse>> release(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String taskId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @RestHeader(IfMatch.HEADER) String ifMatch) {
    WorkspaceId workspace = new WorkspaceId(workspaceId);
    TaskId task = new TaskId(taskId);
    return commands.run(workspace, ReleaseTask.REQUIRED, task,
        idempotencyKey, command -> releaseTask
            .execute(new ReleaseTask.Command(new TaskTarget(workspace, task),
                IfMatch.revision(ifMatch), command))
            .flatMap(replies::task),
        receipt -> replies.task(receipt.result()));
  }
}
