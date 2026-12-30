package dev.processplatform.task.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;

import dev.processplatform.rest.errors.ErrorResponse;
import dev.processplatform.task.core.application.service.ListTaskActivity;
import dev.processplatform.task.core.application.service.TaskTarget;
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
 * O histórico da tarefa (ADR 0045): os fatos que cada gravação dela grava na
 * mesma transação, com o autor, o instante, a correlação e a causa, sem
 * expiração. A tarefa de outro workspace, a que não existe e a que a pessoa
 * não vê respondem {@code 404}, como na leitura dela.
 */
@Tag(name = "Task Activity Resource")
@Path("/v1/workspaces/{workspaceId}/tasks/{taskId}/activity")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class TaskActivityResource {

  private final ListTaskActivity listTaskActivity;

  TaskActivityResource(ListTaskActivity listTaskActivity) {
    this.listTaskActivity = listTaskActivity;
  }

  @APIResponse(responseCode = "200",
      description = "Página do histórico, do registro mais recente ao mais"
          + " antigo",
      content = @Content(
          schema = @Schema(implementation = TaskActivityResponse.class)))
  @APIResponse(responseCode = "400", description = "Cursor inválido",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404",
      description = "Tarefa não encontrada ou que a pessoa não vê",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "500", description = "Erro interno",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  public Uni<TaskActivityResponse> list(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String taskId,
      @Parameter(
          description = "O nextCursor da página anterior") @RestQuery String cursor) {
    return listTaskActivity
        .execute(new ListTaskActivity.Command(
            new TaskTarget(new WorkspaceId(workspaceId), new TaskId(taskId)),
            ListQuery.given(cursor).orElse(null)))
        .map(TaskActivityResponse::of);
  }
}
