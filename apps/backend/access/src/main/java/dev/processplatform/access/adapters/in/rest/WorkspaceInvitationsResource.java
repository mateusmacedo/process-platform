package dev.processplatform.access.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.ResponseStatus;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;

import dev.processplatform.access.core.application.service.InvitePerson;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/** NOTE: quem pode convidar e com qual papel é decidido pelo núcleo. */
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/workspaces/{id}/invitations")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class WorkspaceInvitationsResource {

  private static final int CREATED = 201;

  private final Caller caller;
  private final InvitePerson invitePerson;
  private final KeyedRequests keyed;

  WorkspaceInvitationsResource(Caller caller, InvitePerson invitePerson,
      KeyedRequests keyed) {
    this.caller = caller;
    this.invitePerson = invitePerson;
    this.keyed = keyed;
  }

  @APIResponse(responseCode = "201",
      headers = @Header(ref = IfMatch.ETAG),
      description = "Convite enviado: o membro, pendente até o primeiro "
          + "acesso, ou ativo quando a pessoa já tinha cadastro",
      content = @Content(
          schema = @Schema(implementation = MemberResponse.class)))
  @APIResponse(responseCode = "400", description = "Entrada inválida",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403",
      description = "Sem permissão, ou a pessoa está desativada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Workspace não encontrado",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "A pessoa já participa do workspace, ou já existe no "
          + "provedor de identidade sem cadastro aqui",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "503",
      description = "O provedor de identidade não respondeu",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @ResponseStatus(CREATED)
  public Uni<MemberResponse> invite(@RestPath @NotBlank String id,
      @NotNull @Valid InvitationRequest request,
      @RestHeader(KeyedRequests.HEADER) @Parameter(
          required = true) String key) {
    return keyed
        .run("invite_person", key,
            command -> caller.actor()
                .flatMap(actor -> invitePerson.execute(new InvitePerson.Command(
                    actor, new WorkspaceId(id), request.name(), request.email(),
                    new RoleId(request.roleId())), command)))
        .map(answer -> MemberResponse.of(answer.value()));
  }
}
