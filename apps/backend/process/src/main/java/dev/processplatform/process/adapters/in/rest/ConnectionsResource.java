package dev.processplatform.process.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;
import org.jboss.resteasy.reactive.RestResponse.ResponseBuilder;

import dev.processplatform.process.core.application.service.ChangeConnection;
import dev.processplatform.process.core.application.service.CreateConnection;
import dev.processplatform.process.core.application.service.ListConnections;
import dev.processplatform.process.core.application.service.RemoveConnection;
import dev.processplatform.process.core.application.service.ViewConnection;
import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * NOTE: as conexões do workspace (ADR 0044), administradas por quem tem
 * {@code workspace:manage}; a lista e a leitura de uma conexão aceitam também
 * {@code processes:read}, de quem desenha processos e escolhe a conexão do
 * bloco, e a leitura de uma conexão aceita o client de máquina do {@code run},
 * com o escopo de leitura. Conexão de outro workspace
 * responde {@code 404}. O segredo só é escrito: nenhuma resposta o traz. A
 * alteração e a remoção exigem o {@code If-Match} com a revisão lida
 * ({@code 428} sem ele, {@code 412} com revisão velha), como nas rotas de
 * processo; o {@code ETag} das respostas é a revisão.
 */
@APIResponse(responseCode = "400",
    description = "Entrada inválida: corpo, parâmetro ou campo da conexão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão no workspace",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/connections")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class ConnectionsResource {

  private final ListConnections listConnections;
  private final CreateConnection createConnection;
  private final ViewConnection viewConnection;
  private final ChangeConnection changeConnection;
  private final RemoveConnection removeConnection;

  private final KeyedRequests keyed;

  ConnectionsResource(ListConnections listConnections,
      CreateConnection createConnection, ViewConnection viewConnection,
      ChangeConnection changeConnection, RemoveConnection removeConnection,
      KeyedRequests keyed) {
    this.listConnections = listConnections;
    this.createConnection = createConnection;
    this.viewConnection = viewConnection;
    this.changeConnection = changeConnection;
    this.removeConnection = removeConnection;
    this.keyed = keyed;
  }

  @APIResponse(responseCode = "200",
      description = "As conexões do workspace, por nome",
      content = @Content(
          schema = @Schema(implementation = ConnectionsResponse.class)))
  @GET
  public Uni<ConnectionsResponse> list(
      @RestPath @NotBlank String workspaceId) {
    return listConnections
        .execute(new ListConnections.Command(new WorkspaceId(workspaceId)))
        .map(ConnectionsResponse::of);
  }

  @APIResponse(responseCode = "201", headers = {@Header(ref = IfMatch.ETAG),
      @Header(ref = ProcessReplies.LOCATION)},
      description = "Conexão criada; o segredo, quando veio, está no cofre",
      content = @Content(
          schema = @Schema(implementation = ConnectionResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Outra conexão do workspace já tem o nome"
          + " (connection_name_taken)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "422",
      description = "O destino não serve ao tipo da conexão"
          + " (invalid_destination)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Consumes(MediaType.APPLICATION_JSON)
  public Uni<RestResponse<ConnectionResponse>> create(
      @RestPath @NotBlank String workspaceId,
      @RestHeader(KeyedRequests.HEADER) @NotNull @Pattern(
          regexp = KeyedRequests.FORMAT) String idempotencyKey,
      @NotNull CreateConnectionRequest request) {
    WorkspaceId workspace = new WorkspaceId(workspaceId);
    return createConnection
        .execute(new CreateConnection.Command(workspace, request.name(),
            request.type(), request.destination(), request.capacity(),
            request.idempotencyHeader(), request.authHeader(),
            request.ratePerMinute(), request.allowedRecipientDomains(),
            SecretInput.ofCreation(request.secret()),
            keyed.keyFor("createConnection", idempotencyKey)))
        .map(ConnectionsResource::created);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = IfMatch.ETAG),
      description = "A conexão, com a revisão no ETag",
      content = @Content(
          schema = @Schema(implementation = ConnectionResponse.class)))
  @APIResponse(responseCode = "404",
      description = "A conexão não existe no workspace"
          + " (connection_not_found)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  @Path("/{connectionId}")
  @OpenToMachine
  @OpenToActivityWorker
  public Uni<RestResponse<ConnectionResponse>> view(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String connectionId) {
    return viewConnection
        .execute(new ViewConnection.Command(new WorkspaceId(workspaceId),
            new ConnectionId(connectionId)))
        .map(ConnectionsResource::current);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = IfMatch.ETAG),
      description = "Conexão alterada, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = ConnectionResponse.class)))
  @APIResponse(responseCode = "404",
      description = "A conexão não existe no workspace"
          + " (connection_not_found)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Outra conexão do workspace já tem o nome"
          + " (connection_name_taken)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "A conexão mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "428", description = "Falta o If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "422",
      description = "O destino não serve ao tipo da conexão"
          + " (invalid_destination)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PATCH
  @Path("/{connectionId}")
  @Consumes(MediaType.APPLICATION_JSON)
  public Uni<RestResponse<ConnectionResponse>> change(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String connectionId,
      @RestHeader("If-Match") String ifMatch,
      @RestHeader(KeyedRequests.HEADER) @NotNull @Pattern(
          regexp = KeyedRequests.FORMAT) String idempotencyKey,
      @NotNull ChangeConnectionRequest request) {
    long expected = IfMatch.connection(ifMatch);
    return changeConnection
        .execute(new ChangeConnection.Command(new WorkspaceId(workspaceId),
            new ConnectionId(connectionId), request.type(),
            SecretInput.changesOf(request), expected,
            keyed.keyFor("changeConnection", idempotencyKey)))
        .map(ConnectionsResource::current);
  }

  @APIResponse(responseCode = "204",
      description = "Conexão e segredo removidos")
  @APIResponse(responseCode = "404",
      description = "A conexão não existe no workspace"
          + " (connection_not_found)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Uma versão publicada usa a conexão (connection_in_use)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "A conexão mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "428", description = "Falta o If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @DELETE
  @Path("/{connectionId}")
  public Uni<RestResponse<Void>> remove(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String connectionId,
      @RestHeader("If-Match") String ifMatch,
      @RestHeader(KeyedRequests.HEADER) @NotNull @Pattern(
          regexp = KeyedRequests.FORMAT) String idempotencyKey) {
    long expected = IfMatch.connection(ifMatch);
    return removeConnection
        .execute(new RemoveConnection.Command(new WorkspaceId(workspaceId),
            new ConnectionId(connectionId), expected,
            keyed.keyFor("removeConnection", idempotencyKey)))
        .map(done -> ResponseBuilder.<Void>noContent().build());
  }

  private static RestResponse<ConnectionResponse> current(
      Connection connection) {
    return ResponseBuilder.ok(ConnectionResponse.of(connection))
        .header(IfMatch.ETAG, IfMatch.toEtag(connection.revision())).build();
  }

  private static RestResponse<ConnectionResponse> created(
      Connection connection) {
    return ResponseBuilder
        .create(RestResponse.Status.CREATED, ConnectionResponse.of(connection))
        .header(IfMatch.ETAG, IfMatch.toEtag(connection.revision()))
        .header(ProcessReplies.LOCATION, "/v1/workspaces/"
            + connection.workspace().value() + "/connections/"
            + connection.id().value())
        .build();
  }
}
