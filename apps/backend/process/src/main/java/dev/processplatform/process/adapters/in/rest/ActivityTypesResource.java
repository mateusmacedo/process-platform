package dev.processplatform.process.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestPath;

import dev.processplatform.process.core.application.service.ListActivityTypes;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.constraints.NotBlank;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/** O catálogo das atividades automáticas, uma entrada por versão. */
@APIResponse(responseCode = "403", description = "Sem permissão no workspace",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/activity-types")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class ActivityTypesResource {

  private final ListActivityTypes listActivityTypes;

  ActivityTypesResource(ListActivityTypes listActivityTypes) {
    this.listActivityTypes = listActivityTypes;
  }

  @APIResponse(responseCode = "200",
      description = "As atividades do catálogo, todas as versões, e as "
          + "interfaces embutidas com as operações",
      content = @Content(
          schema = @Schema(implementation = ActivityTypesResponse.class)))
  @GET
  public Uni<ActivityTypesResponse> list(
      @RestPath @NotBlank String workspaceId) {
    return listActivityTypes
        .execute(new ListActivityTypes.Command(new WorkspaceId(workspaceId)))
        .map(ActivityTypesResponse::of);
  }
}
