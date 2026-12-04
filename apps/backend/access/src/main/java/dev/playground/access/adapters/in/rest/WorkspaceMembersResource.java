package dev.playground.access.adapters.in.rest;

import dev.playground.access.core.access.application.service.AssignMember;
import dev.playground.access.core.access.application.service.RemoveMember;
import dev.playground.access.core.access.domain.model.PersonId;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import dev.playground.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestPath;

/** NOTE: quem pode atribuir e remover membros é decidido pelo núcleo. */
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/workspaces/{id}/members")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class WorkspaceMembersResource {

  private final Caller caller;
  private final AssignMember assignMember;
  private final RemoveMember removeMember;

  WorkspaceMembersResource(Caller caller, AssignMember assignMember,
      RemoveMember removeMember) {
    this.caller = caller;
    this.assignMember = assignMember;
    this.removeMember = removeMember;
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
  @Path("/{personId}")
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
  @Path("/{personId}")
  public Uni<Void> removeMember(@RestPath @NotBlank String id,
      @RestPath @NotBlank String personId) {
    return caller.actor().flatMap(actor -> removeMember.execute(actor,
        new WorkspaceId(id), new PersonId(personId)));
  }
}
