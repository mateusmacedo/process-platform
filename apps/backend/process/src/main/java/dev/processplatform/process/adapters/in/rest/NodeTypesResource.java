package dev.processplatform.process.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestPath;

import dev.processplatform.process.core.application.service.ListNodeTypes;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.constraints.NotBlank;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/** O catálogo dos tipos de nó, com portas e campos de configuração. */
@APIResponse(responseCode = "403", description = "Sem permissão no workspace",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/node-types")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class NodeTypesResource {

  private final ListNodeTypes listNodeTypes;

  NodeTypesResource(ListNodeTypes listNodeTypes) {
    this.listNodeTypes = listNodeTypes;
  }

  @APIResponse(responseCode = "200",
      description = "O catálogo dos tipos de nó, com portas e campos",
      content = @Content(
          schema = @Schema(implementation = NodeTypesResponse.class)))
  @GET
  public Uni<NodeTypesResponse> list(@RestPath @NotBlank String workspaceId) {
    return listNodeTypes
        .execute(new ListNodeTypes.Command(new WorkspaceId(workspaceId)))
        .map(NodeTypesResponse::of);
  }
}
