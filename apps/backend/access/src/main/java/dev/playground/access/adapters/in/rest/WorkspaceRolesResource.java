package dev.playground.access.adapters.in.rest;

import dev.playground.access.core.access.application.service.CreateRole;
import dev.playground.access.core.access.application.service.UpdateRole;
import dev.playground.access.core.access.domain.model.RoleId;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import dev.playground.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.ResponseStatus;
import org.jboss.resteasy.reactive.RestPath;

/** NOTE: quem pode criar e alterar papéis é decidido pelo núcleo. */
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/workspaces/{id}/roles")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class WorkspaceRolesResource {

  private static final int CREATED = 201;

  private final Caller caller;
  private final CreateRole createRole;
  private final UpdateRole updateRole;

  WorkspaceRolesResource(Caller caller, CreateRole createRole,
      UpdateRole updateRole) {
    this.caller = caller;
    this.createRole = createRole;
    this.updateRole = updateRole;
  }

  @APIResponse(responseCode = "201", description = "Papel criado",
      content = @Content(schema = @Schema(implementation = RoleResponse.class)))
  @APIResponse(responseCode = "400", description = "Entrada inválida",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Não encontrado",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @ResponseStatus(CREATED)
  public Uni<RoleResponse> createRole(@RestPath @NotBlank String id,
      @NotNull @Valid RoleRequest request) {
    return caller.actor()
        .flatMap(actor -> createRole.execute(new CreateRole.Command(actor,
            new WorkspaceId(id), request.name(), request.granted())))
        .map(RoleResponse::of);
  }

  @APIResponse(responseCode = "200", description = "Papel alterado",
      content = @Content(schema = @Schema(implementation = RoleResponse.class)))
  @APIResponse(responseCode = "400", description = "Entrada inválida",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Não encontrado",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PUT
  @Path("/{roleId}")
  public Uni<RoleResponse> updateRole(@RestPath @NotBlank String id,
      @RestPath @NotBlank String roleId,
      @NotNull @Valid RoleRequest request) {
    return caller.actor()
        .flatMap(actor -> updateRole.execute(new UpdateRole.Command(actor,
            new WorkspaceId(id), new RoleId(roleId), request.name(),
            request.granted())))
        .map(RoleResponse::of);
  }
}
