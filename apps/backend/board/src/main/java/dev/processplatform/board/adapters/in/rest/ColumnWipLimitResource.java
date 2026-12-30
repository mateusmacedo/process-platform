package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.board.core.application.service.RemoveWipLimit;
import dev.processplatform.board.core.application.service.SetWipLimit;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

/**
 * O limite de cartões da coluna, comando de política (ADR 0037): o
 * {@code PUT} define o limite, e o {@code DELETE} o tira. O {@code If-Match}
 * é opcional.
 */
@APIResponse(responseCode = "400",
    description = "Entrada inválida ou Idempotency-Key ausente",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404", description = "Não encontrado",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "409",
    description = "A regra da coluna ou do quadro recusa o comando, ou a chave"
        + " de idempotência já foi usada em outro pedido",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "412",
    description = "A coluna mudou desde a leitura do If-Match",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Tag(name = "Columns Resource")
@Path("/v1/workspaces/{workspaceId}/boards/{boardId}/columns/{columnId}/wip-limit")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class ColumnWipLimitResource {

  private final SetWipLimit setWipLimit;
  private final RemoveWipLimit removeWipLimit;
  private final ColumnCommands columnCommands;

  ColumnWipLimitResource(SetWipLimit setWipLimit, RemoveWipLimit removeWipLimit,
      ColumnCommands columnCommands) {
    this.setWipLimit = setWipLimit;
    this.removeWipLimit = removeWipLimit;
    this.columnCommands = columnCommands;
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Limite de cartões definido, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = ColumnResponse.class)))
  @PUT
  public Uni<RestResponse<ColumnResponse>> setWipLimit(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestPath @NotBlank String columnId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid WipLimitRequest request) {
    return columnCommands.run(
        new ColumnCommands.Addressed(workspaceId, boardId, columnId, ifMatch),
        SetWipLimit.REQUIRED,
        idempotencyKey, target -> setWipLimit
            .execute(new SetWipLimit.Command(target, request.toLimit())));
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Limite de cartões tirado, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = ColumnResponse.class)))
  @DELETE
  public Uni<RestResponse<ColumnResponse>> removeWipLimit(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestPath @NotBlank String columnId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return columnCommands.run(
        new ColumnCommands.Addressed(workspaceId, boardId, columnId, ifMatch),
        RemoveWipLimit.REQUIRED,
        idempotencyKey, removeWipLimit::execute);
  }
}
