package dev.processplatform.task.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;

import dev.processplatform.rest.errors.ErrorResponse;
import dev.processplatform.task.core.application.service.ListMyTasks;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.constraints.NotBlank;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * A caixa de tarefas de quem pede no workspace: as tarefas que têm entre os
 * candidatos a própria pessoa, um papel ou um agrupamento que ela tem agora
 * (lidos do {@code access} a cada página) ou qualquer membro, na mesma ordem
 * da lista do workspace e cada uma uma vez só.
 *
 * <p>
 * NOTE: parâmetro vazio é o mesmo que ausente. O papel ou o agrupamento ganho
 * entre duas páginas entra na página seguinte a partir das tarefas mais antigas
 * dele, então uma tarefa já entregue por outro candidato pode voltar; o
 * perdido sai. Uma página pode vir com menos tarefas, até nenhuma, e ainda ter
 * a seguinte.
 */
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Tag(name = "Tasks Resource")
@Path("/v1/workspaces/{workspaceId}/me/tasks")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class MyTasksResource {

  private final ListMyTasks listMyTasks;
  private final TaskReplies replies;

  MyTasksResource(ListMyTasks listMyTasks, TaskReplies replies) {
    this.listMyTasks = listMyTasks;
    this.replies = replies;
  }

  @APIResponse(responseCode = "200",
      description = "Uma página das tarefas de quem pede, pelo estado e,"
          + " dentro dele, da aberta há mais tempo para a mais nova",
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
      @Parameter(
          description = "O nextCursor da página anterior") @RestQuery String cursor) {
    WorkspaceId workspace = new WorkspaceId(workspaceId);
    return Uni.createFrom()
        .deferred(() -> listMyTasks.execute(new ListMyTasks.Command(workspace,
            ListQuery.stateOf(state), ListQuery.given(cursor).orElse(null))))
        .flatMap(page -> replies.page(workspace, page));
  }
}
