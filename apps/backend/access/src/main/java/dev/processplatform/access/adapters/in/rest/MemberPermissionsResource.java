package dev.processplatform.access.adapters.in.rest;

import jakarta.validation.constraints.NotBlank;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestPath;

import dev.processplatform.access.core.application.service.ListMemberPermissions;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;

@APIResponse(responseCode = "401", description = "Token ausente ou inválido")
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/workspaces/{id}/members/{personId}/permissions")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
public class MemberPermissionsResource {

  private final MachineCaller machine;
  private final ListMemberPermissions listMemberPermissions;

  MemberPermissionsResource(MachineCaller machine,
      ListMemberPermissions listMemberPermissions) {
    this.machine = machine;
    this.listMemberPermissions = listMemberPermissions;
  }

  @APIResponse(responseCode = "200",
      description = "Permissões da pessoa no workspace")
  @APIResponse(responseCode = "403",
      description = "Token de máquina sem o escopo de permissões",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404",
      description = "Workspace excluído ou inexistente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "503",
      description = "Provedor de identidade indisponível",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  public Uni<MemberPermissionsResponse> permissions(
      @RestPath @NotBlank String id, @RestPath @NotBlank String personId) {
    machine.requirePermissionsScope();
    return listMemberPermissions
        .execute(new WorkspaceId(id), new PersonId(personId))
        .map(found -> new MemberPermissionsResponse(
            found.stream().map(Permission::code).sorted().toList()));
  }
}
