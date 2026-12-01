package dev.playground.access.adapters.in.rest;

import dev.playground.access.core.access.application.service.AssignMember;
import dev.playground.access.core.access.application.service.CreateRole;
import dev.playground.access.core.access.application.service.CreateWorkspace;
import dev.playground.access.core.access.application.service.ListWorkspaces;
import dev.playground.access.core.access.application.service.RemoveMember;
import dev.playground.access.core.access.application.service.UpdateRole;
import dev.playground.access.core.access.application.service.ViewWorkspace;
import dev.playground.access.core.access.domain.model.PersonId;
import dev.playground.access.core.access.domain.model.RoleId;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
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
import org.jboss.resteasy.reactive.RestQuery;

/**
 * NOTE: a autorização é do núcleo. Cada rota só identifica quem chama, traduz
 * a entrada já validada e chama o caso de uso.
 */
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/workspaces")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class WorkspacesResource {

  private static final int CREATED = 201;

  private final Caller caller;
  private final CreateWorkspace createWorkspace;
  private final ListWorkspaces listWorkspaces;
  private final ViewWorkspace viewWorkspace;
  private final CreateRole createRole;
  private final UpdateRole updateRole;
  private final AssignMember assignMember;
  private final RemoveMember removeMember;

  WorkspacesResource(Caller caller, CreateWorkspace createWorkspace,
      ListWorkspaces listWorkspaces, ViewWorkspace viewWorkspace,
      CreateRole createRole, UpdateRole updateRole, AssignMember assignMember,
      RemoveMember removeMember) {
    this.caller = caller;
    this.createWorkspace = createWorkspace;
    this.listWorkspaces = listWorkspaces;
    this.viewWorkspace = viewWorkspace;
    this.createRole = createRole;
    this.updateRole = updateRole;
    this.assignMember = assignMember;
    this.removeMember = removeMember;
  }

  @APIResponse(responseCode = "201", description = "Workspace criado",
      content = @Content(
          schema = @Schema(implementation = WorkspaceResponse.class)))
  @APIResponse(responseCode = "400", description = "Entrada inválida",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @ResponseStatus(CREATED)
  public Uni<WorkspaceResponse> create(
      @NotNull @Valid WorkspaceRequest request) {
    return caller.actor()
        .flatMap(actor -> createWorkspace.execute(actor, request.name()))
        .map(WorkspaceResponse::of);
  }

  @APIResponse(responseCode = "200",
      description = "Página dos workspaces que quem chama pode usar",
      content = @Content(
          schema = @Schema(implementation = WorkspacesResponse.class)))
  @APIResponse(responseCode = "400", description = "Entrada inválida",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  public Uni<WorkspacesResponse> list(@RestQuery String cursor) {
    return caller.actor()
        .flatMap(actor -> listWorkspaces
            .execute(new ListWorkspaces.Command(actor, cursor)))
        .map(WorkspacesResponse::of);
  }

  @APIResponse(responseCode = "200",
      description = "O workspace, os papéis e os membros",
      content = @Content(
          schema = @Schema(implementation = WorkspaceDetailsResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Não encontrado",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  @Path("/{id}")
  public Uni<WorkspaceDetailsResponse> view(@RestPath @NotBlank String id) {
    return caller.actor()
        .flatMap(actor -> viewWorkspace.execute(actor, new WorkspaceId(id)))
        .map(WorkspaceDetailsResponse::of);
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
  @Path("/{id}/roles")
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
  @Path("/{id}/roles/{roleId}")
  public Uni<RoleResponse> updateRole(@RestPath @NotBlank String id,
      @RestPath @NotBlank String roleId,
      @NotNull @Valid RoleRequest request) {
    return caller.actor()
        .flatMap(actor -> updateRole.execute(new UpdateRole.Command(actor,
            new WorkspaceId(id), new RoleId(roleId), request.name(),
            request.granted())))
        .map(RoleResponse::of);
  }

  @APIResponse(responseCode = "200", description = "Membro atribuído",
      content = @Content(
          schema = @Schema(implementation = MemberResponse.class)))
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
  @Path("/{id}/members/{personId}")
  public Uni<MemberResponse> assignMember(@RestPath @NotBlank String id,
      @RestPath @NotBlank String personId,
      @NotNull @Valid MemberRequest request) {
    return caller.actor()
        .flatMap(actor -> assignMember.execute(new AssignMember.Command(actor,
            new WorkspaceId(id), new PersonId(personId), request.assigned())))
        .map(MemberResponse::of);
  }

  @APIResponse(responseCode = "204", description = "Membro removido")
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Não encontrado",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @DELETE
  @Path("/{id}/members/{personId}")
  public Uni<Void> removeMember(@RestPath @NotBlank String id,
      @RestPath @NotBlank String personId) {
    return caller.actor().flatMap(actor -> removeMember.execute(actor,
        new WorkspaceId(id), new PersonId(personId)));
  }
}
