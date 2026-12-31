package dev.processplatform.access.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;

import dev.processplatform.access.core.application.service.AssignMember;
import dev.processplatform.access.core.application.service.ChangeMemberAttributes;
import dev.processplatform.access.core.application.service.RemoveMember;
import dev.processplatform.access.core.application.service.ViewMember;
import dev.processplatform.access.core.domain.model.ExpectedRevision;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

/** NOTE: quem pode ver, atribuir e remover membros é decidido pelo núcleo. */
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/workspaces/{id}/members")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class WorkspaceMembersResource {

  private final Caller caller;
  private final ViewMember viewMember;
  private final AssignMember assignMember;
  private final RemoveMember removeMember;
  private final ChangeMemberAttributes changeAttributes;
  private final KeyedRequests keyed;

  WorkspaceMembersResource(Caller caller, ViewMember viewMember,
      AssignMember assignMember, RemoveMember removeMember,
      ChangeMemberAttributes changeAttributes,
      KeyedRequests keyed) {
    this.caller = caller;
    this.viewMember = viewMember;
    this.assignMember = assignMember;
    this.removeMember = removeMember;
    this.changeAttributes = changeAttributes;
    this.keyed = keyed;
  }

  @APIResponse(responseCode = "200",
      headers = @Header(ref = IfMatch.ETAG), description = "O membro",
      content = @Content(
          schema = @Schema(implementation = MemberResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404",
      description = "Workspace não encontrado ou pessoa que não participa dele",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  @Path("/{personId}")
  public Uni<MemberResponse> viewMember(@RestPath @NotBlank String id,
      @RestPath @NotBlank String personId) {
    return caller.actor()
        .flatMap(actor -> viewMember.execute(actor, new WorkspaceId(id),
            new PersonId(personId)))
        .map(MemberResponse::of);
  }

  @APIResponse(responseCode = "409", description = "Conflito",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "200",
      headers = @Header(ref = IfMatch.ETAG), description = "Membro atribuído",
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
  @APIResponse(responseCode = "412",
      description = "O registro mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "428", description = "Falta o If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PUT
  @Path("/{personId}")
  public Uni<MemberResponse> assignMember(@RestPath @NotBlank String id,
      @RestPath @NotBlank String personId,
      @NotNull @Valid MemberRequest request,
      @RestHeader(IfMatch.HEADER) String ifMatch,
      @RestHeader(KeyedRequests.HEADER) @Parameter(
          required = true) String key) {
    ExpectedRevision expected = IfMatch.revision(ifMatch);
    return keyed
        .run("assign_member", key,
            command -> caller.actor()
                .flatMap(actor -> assignMember.execute(new AssignMember.Command(
                    actor, new WorkspaceId(id), new PersonId(personId),
                    request.assigned(), expected),
                    command)))
        .map(answer -> MemberResponse.of(answer.value()));
  }

  @APIResponse(responseCode = "200",
      headers = @Header(ref = IfMatch.ETAG),
      description = "Atributos alterados",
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
  @APIResponse(responseCode = "409",
      description = "Chave repetida em outro pedido "
          + "(idempotency_key_reused) ou gravação disputada (conflict)",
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
  @Path("/{personId}/attributes")
  public Uni<MemberResponse> changeAttributes(@RestPath @NotBlank String id,
      @RestPath @NotBlank String personId,
      @NotNull @Valid MemberAttributesRequest request, HttpHeaders headers,
      @RestHeader(IfMatch.HEADER) String ifMatch,
      @RestHeader(KeyedRequests.HEADER) @Parameter(
          required = true) String key) {
    DirectoryLog log = DirectoryLog.of(id, headers);
    ExpectedRevision expected = IfMatch.revision(ifMatch);
    return keyed
        .run("change_member_attributes", key,
            command -> caller.actor()
                .flatMap(actor -> changeAttributes.execute(
                    new ChangeMemberAttributes.Command(actor,
                        new WorkspaceId(id), new PersonId(personId),
                        request.described(), expected),
                    command)))
        .invoke(answer -> {
          if (!answer.replayed()) {
            log.attributesChanged(answer.value().keys());
          }
        }).map(answer -> MemberResponse.of(answer.value().member()));
  }

  @APIResponse(responseCode = "400", description = "Entrada inválida",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "204", description = "Membro removido")
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Não encontrado",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Pessoa em agrupamentos demais, ou chave repetida em "
          + "outro pedido (idempotency_key_reused)",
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
  @Path("/{personId}")
  public Uni<Void> removeMember(@RestPath @NotBlank String id,
      @RestPath @NotBlank String personId, HttpHeaders headers,
      @RestHeader(IfMatch.HEADER) String ifMatch,
      @RestHeader(KeyedRequests.HEADER) @Parameter(
          required = true) String key) {
    DirectoryLog log = DirectoryLog.of(id, headers);
    ExpectedRevision expected = IfMatch.revision(ifMatch);
    return keyed
        .run("remove_member", key,
            command -> caller.actor()
                .flatMap(actor -> removeMember.execute(actor,
                    new WorkspaceId(id), new PersonId(personId), expected,
                    command)))
        .invoke(answer -> {
          if (!answer.replayed()) {
            answer.value().forEach(log::memberRemoved);
          }
        }).replaceWithVoid();
  }
}
