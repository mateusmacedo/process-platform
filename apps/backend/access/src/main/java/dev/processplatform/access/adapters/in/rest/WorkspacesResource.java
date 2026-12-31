package dev.processplatform.access.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.ResponseStatus;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;

import dev.processplatform.access.core.application.service.CreateWorkspace;
import dev.processplatform.access.core.application.service.DeleteWorkspace;
import dev.processplatform.access.core.application.service.ListWorkspaces;
import dev.processplatform.access.core.application.service.RenameWorkspace;
import dev.processplatform.access.core.application.service.ViewWorkspace;
import dev.processplatform.access.core.domain.model.ExpectedRevision;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorReplies;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

/**
 * NOTE: a autorização é do núcleo. Cada rota só identifica quem chama, traduz
 * a entrada já validada e chama o caso de uso. A exclusão leva também o
 * {@code requestId} do pedido, a correlação do evento que ela grava (ADR
 * 0046).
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
  private final RenameWorkspace renameWorkspace;
  private final DeleteWorkspace deleteWorkspace;
  private final KeyedRequests keyed;

  WorkspacesResource(Caller caller, CreateWorkspace createWorkspace,
      ListWorkspaces listWorkspaces, ViewWorkspace viewWorkspace,
      RenameWorkspace renameWorkspace, DeleteWorkspace deleteWorkspace,
      KeyedRequests keyed) {
    this.caller = caller;
    this.createWorkspace = createWorkspace;
    this.listWorkspaces = listWorkspaces;
    this.viewWorkspace = viewWorkspace;
    this.renameWorkspace = renameWorkspace;
    this.deleteWorkspace = deleteWorkspace;
    this.keyed = keyed;
  }

  @APIResponse(responseCode = "409", description = "Conflito",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "201",
      headers = @Header(ref = IfMatch.ETAG), description = "Workspace criado",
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
      @NotNull @Valid WorkspaceRequest request,
      @RestHeader(KeyedRequests.HEADER) @Parameter(
          required = true) String key) {
    return keyed
        .run("create_workspace", key,
            command -> caller.actor().flatMap(actor -> createWorkspace
                .execute(actor, request.name(), command)))
        .map(answer -> WorkspaceResponse.of(answer.value()));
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
      headers = @Header(ref = IfMatch.ETAG),
      description = "O workspace, os papéis, os agrupamentos e os membros",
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

  @APIResponse(responseCode = "200",
      headers = @Header(ref = IfMatch.ETAG),
      description = "Workspace renomeado",
      content = @Content(
          schema = @Schema(implementation = WorkspaceResponse.class)))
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
  @PATCH
  @Path("/{id}")
  public Uni<WorkspaceResponse> rename(@RestPath @NotBlank String id,
      @NotNull @Valid WorkspaceRequest request,
      @RestHeader(IfMatch.HEADER) String ifMatch,
      @RestHeader(KeyedRequests.HEADER) @Parameter(
          required = true) String key) {
    ExpectedRevision expected = IfMatch.revision(ifMatch);
    return keyed
        .run("rename_workspace", key,
            command -> caller.actor()
                .flatMap(actor -> renameWorkspace.execute(
                    new RenameWorkspace.Command(actor, new WorkspaceId(id),
                        request.name(), expected),
                    command)))
        .map(answer -> WorkspaceResponse.of(answer.value()));
  }

  @APIResponse(responseCode = "400", description = "Entrada inválida",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "204", description = "Workspace excluído")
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
  @Path("/{id}")
  public Uni<Void> delete(@RestPath @NotBlank String id,
      HttpHeaders headers,
      @RestHeader(IfMatch.HEADER) String ifMatch,
      @RestHeader(KeyedRequests.HEADER) @Parameter(
          required = true) String key) {
    String requestId = ErrorReplies.requestId(headers);
    ExpectedRevision expected = IfMatch.revision(ifMatch);
    return keyed
        .run("delete_workspace", key,
            command -> caller.actor()
                .flatMap(actor -> deleteWorkspace.execute(
                    new DeleteWorkspace.Command(actor, new WorkspaceId(id),
                        requestId, expected),
                    command)))
        .replaceWithVoid();
  }
}
