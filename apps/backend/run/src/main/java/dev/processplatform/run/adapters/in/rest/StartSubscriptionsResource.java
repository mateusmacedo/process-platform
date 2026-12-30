package dev.processplatform.run.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestPath;

import dev.processplatform.rest.errors.ErrorResponse;
import dev.processplatform.run.core.application.service.ListStartSubscriptions;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.constraints.NotBlank;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * Os Inícios que os vínculos por evento de um quadro inscreveram, com a
 * permissão {@code executions:read}, para a tela do vínculo dizer o próximo
 * disparo e a última ocorrência.
 */
@Tag(name = "Runs Resource")
@Path("/v1/workspaces/{workspaceId}/boards/{boardId}/start-subscriptions")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class StartSubscriptionsResource {

  private final ListStartSubscriptions listStartSubscriptions;

  StartSubscriptionsResource(ListStartSubscriptions listStartSubscriptions) {
    this.listStartSubscriptions = listStartSubscriptions;
  }

  @APIResponse(responseCode = "200",
      description = "Os Inícios inscritos pelos vínculos por evento do quadro",
      content = @Content(schema = @Schema(
          implementation = StartSubscriptionsResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "500", description = "Erro interno",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  public Uni<StartSubscriptionsResponse> list(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId) {
    return listStartSubscriptions
        .execute(new ListStartSubscriptions.Command(
            new WorkspaceId(workspaceId), new BoardId(boardId)))
        .map(StartSubscriptionsResponse::of);
  }
}
