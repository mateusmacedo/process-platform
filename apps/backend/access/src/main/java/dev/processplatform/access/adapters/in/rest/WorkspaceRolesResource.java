package dev.processplatform.access.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.ResponseStatus;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;

import dev.processplatform.access.core.application.service.CreateRole;
import dev.processplatform.access.core.application.service.DeleteRole;
import dev.processplatform.access.core.application.service.UpdateRole;
import dev.processplatform.access.core.domain.model.ExpectedRevision;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/** NOTE: quem pode criar, alterar e excluir papéis é decidido pelo núcleo. */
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
  private final DeleteRole deleteRole;
  private final KeyedRequests keyed;

  WorkspaceRolesResource(Caller caller, CreateRole createRole,
      UpdateRole updateRole, DeleteRole deleteRole,
      KeyedRequests keyed) {
    this.caller = caller;
    this.createRole = createRole;
    this.updateRole = updateRole;
    this.deleteRole = deleteRole;
    this.keyed = keyed;
  }

  @APIResponse(responseCode = "409", description = "Conflito",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "201",
      headers = @Header(ref = IfMatch.ETAG), description = "Papel criado",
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
      @NotNull @Valid RoleRequest request,
      @RestHeader(KeyedRequests.HEADER) @Parameter(
          required = true) String key) {
    return keyed
        .run("create_role", key,
            command -> caller.actor()
                .flatMap(actor -> createRole.execute(new CreateRole.Command(
                    actor, new WorkspaceId(id), request.name(),
                    request.granted()), command)))
        .map(answer -> RoleResponse.of(answer.value()));
  }

  @APIResponse(responseCode = "200",
      headers = @Header(ref = IfMatch.ETAG), description = "Papel alterado",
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
  @APIResponse(responseCode = "409",
      description = "Último papel que administra papéis (last_admin_role) ou "
          + "gravação disputada (conflict)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O registro mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "428", description = "Falta o If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PUT
  @Path("/{roleId}")
  public Uni<RoleResponse> updateRole(@RestPath @NotBlank String id,
      @RestPath @NotBlank String roleId,
      @NotNull @Valid RoleRequest request,
      @RestHeader(IfMatch.HEADER) String ifMatch,
      @RestHeader(KeyedRequests.HEADER) @Parameter(
          required = true) String key) {
    ExpectedRevision expected = IfMatch.revision(ifMatch);
    return keyed
        .run("update_role", key,
            command -> caller.actor()
                .flatMap(actor -> updateRole.execute(new UpdateRole.Command(
                    actor, new WorkspaceId(id), new RoleId(roleId),
                    request.name(), request.granted(), expected),
                    command)))
        .map(answer -> RoleResponse.of(answer.value()));
  }

  @APIResponse(responseCode = "400", description = "Entrada inválida",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "204", description = "Papel excluído")
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Não encontrado",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Papel em uso (role_in_use), último papel que administra "
          + "papéis (last_admin_role) ou gravação disputada (conflict)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O registro mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "428", description = "Falta o If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @DELETE
  @Path("/{roleId}")
  public Uni<Void> deleteRole(@RestPath @NotBlank String id,
      @RestPath @NotBlank String roleId,
      @RestHeader(IfMatch.HEADER) String ifMatch,
      @RestHeader(KeyedRequests.HEADER) @Parameter(
          required = true) String key) {
    ExpectedRevision expected = IfMatch.revision(ifMatch);
    return keyed
        .run("delete_role", key,
            command -> caller.actor()
                .flatMap(actor -> deleteRole.execute(new DeleteRole.Command(
                    actor, new WorkspaceId(id), new RoleId(roleId), expected),
                    command)))
        .replaceWithVoid();
  }
}
