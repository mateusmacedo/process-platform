package dev.processplatform.access.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.ResponseStatus;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;

import dev.processplatform.access.core.application.service.CreateGroup;
import dev.processplatform.access.core.application.service.DeleteGroup;
import dev.processplatform.access.core.application.service.UpdateGroup;
import dev.processplatform.access.core.domain.model.ExpectedRevision;
import dev.processplatform.access.core.domain.model.GroupId;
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
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

/**
 * Os agrupamentos do diretório do workspace: grupo, cargo e unidade. Eles são
 * lidos junto com o workspace, em {@code GET /workspaces/{id}}.
 *
 * <p>
 * NOTE: quem pode criar, alterar e excluir é decidido pelo núcleo.
 */
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/workspaces/{id}/groups")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class WorkspaceGroupsResource {

  private static final int CREATED = 201;

  private final Caller caller;
  private final CreateGroup createGroup;
  private final UpdateGroup updateGroup;
  private final DeleteGroup deleteGroup;
  private final KeyedRequests keyed;

  WorkspaceGroupsResource(Caller caller, CreateGroup createGroup,
      UpdateGroup updateGroup, DeleteGroup deleteGroup,
      KeyedRequests keyed) {
    this.caller = caller;
    this.createGroup = createGroup;
    this.updateGroup = updateGroup;
    this.deleteGroup = deleteGroup;
    this.keyed = keyed;
  }

  @APIResponse(responseCode = "201",
      headers = @Header(ref = IfMatch.ETAG), description = "Agrupamento criado",
      content = @Content(
          schema = @Schema(implementation = GroupResponse.class)))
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
      description = "Outro agrupamento do mesmo tipo já tem o nome "
          + "(group_name_taken)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @ResponseStatus(CREATED)
  public Uni<GroupResponse> createGroup(@RestPath @NotBlank String id,
      @NotNull @Valid GroupRequest request, HttpHeaders headers,
      @RestHeader(KeyedRequests.HEADER) @Parameter(
          required = true) String key) {
    DirectoryLog log = DirectoryLog.of(id, headers);
    return keyed
        .run("create_group", key,
            command -> caller.actor()
                .flatMap(actor -> createGroup.execute(new CreateGroup.Command(
                    actor, new WorkspaceId(id), request.groupKind(),
                    request.name(), request.people()), command)))
        .invoke(answer -> {
          if (!answer.replayed()) {
            log.groupCreated(answer.value());
          }
        }).map(answer -> GroupResponse.of(answer.value()));
  }

  @APIResponse(responseCode = "200",
      headers = @Header(ref = IfMatch.ETAG),
      description = "Agrupamento alterado",
      content = @Content(
          schema = @Schema(implementation = GroupResponse.class)))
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
      description = "Outro agrupamento do mesmo tipo já tem o nome "
          + "(group_name_taken) ou gravação disputada (conflict)",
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
  @Path("/{groupId}")
  public Uni<GroupResponse> updateGroup(@RestPath @NotBlank String id,
      @RestPath @NotBlank String groupId,
      @NotNull @Valid GroupChangesRequest request, HttpHeaders headers,
      @RestHeader(IfMatch.HEADER) String ifMatch,
      @RestHeader(KeyedRequests.HEADER) @Parameter(
          required = true) String key) {
    DirectoryLog log = DirectoryLog.of(id, headers);
    ExpectedRevision expected = IfMatch.revision(ifMatch);
    return keyed
        .run("update_group", key,
            command -> caller.actor()
                .flatMap(actor -> updateGroup.execute(new UpdateGroup.Command(
                    actor, new WorkspaceId(id), new GroupId(groupId),
                    request.name(), request.people(), expected),
                    command)))
        .invoke(answer -> {
          if (!answer.replayed()) {
            log.groupUpdated(answer.value());
          }
        }).map(answer -> GroupResponse.of(answer.value()));
  }

  @APIResponse(responseCode = "400", description = "Entrada inválida",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "204", description = "Agrupamento excluído")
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
  @DELETE
  @Path("/{groupId}")
  public Uni<Void> deleteGroup(@RestPath @NotBlank String id,
      @RestPath @NotBlank String groupId, HttpHeaders headers,
      @RestHeader(IfMatch.HEADER) String ifMatch,
      @RestHeader(KeyedRequests.HEADER) @Parameter(
          required = true) String key) {
    DirectoryLog log = DirectoryLog.of(id, headers);
    ExpectedRevision expected = IfMatch.revision(ifMatch);
    return keyed
        .run("delete_group", key,
            command -> caller.actor()
                .flatMap(actor -> deleteGroup.execute(new DeleteGroup.Command(
                    actor, new WorkspaceId(id), new GroupId(groupId), expected),
                    command)))
        .invoke(answer -> {
          if (!answer.replayed()) {
            log.groupDeleted(answer.value());
          }
        }).replaceWithVoid();
  }
}
