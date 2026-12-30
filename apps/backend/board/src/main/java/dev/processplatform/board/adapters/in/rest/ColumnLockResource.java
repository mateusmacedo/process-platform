package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.board.core.application.service.LockColumn;
import dev.processplatform.board.core.application.service.UnlockColumn;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

/**
 * A trava da coluna, comando de política (ADR 0037): {@code lock} trava a
 * coluna, e {@code unlock} a destrava. O {@code If-Match} é opcional.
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
@Path("/v1/workspaces/{workspaceId}/boards/{boardId}/columns/{columnId}")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class ColumnLockResource {

  private final LockColumn lockColumn;
  private final UnlockColumn unlockColumn;
  private final ColumnCommands columnCommands;

  ColumnLockResource(LockColumn lockColumn, UnlockColumn unlockColumn,
      ColumnCommands columnCommands) {
    this.lockColumn = lockColumn;
    this.unlockColumn = unlockColumn;
    this.columnCommands = columnCommands;
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Coluna travada, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = ColumnResponse.class)))
  @POST
  @Path("/lock")
  public Uni<RestResponse<ColumnResponse>> lock(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestPath @NotBlank String columnId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return columnCommands.run(
        new ColumnCommands.Addressed(workspaceId, boardId, columnId, ifMatch),
        LockColumn.REQUIRED,
        idempotencyKey, lockColumn::execute);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Coluna destravada, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = ColumnResponse.class)))
  @POST
  @Path("/unlock")
  public Uni<RestResponse<ColumnResponse>> unlock(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestPath @NotBlank String columnId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return columnCommands.run(
        new ColumnCommands.Addressed(workspaceId, boardId, columnId, ifMatch),
        UnlockColumn.REQUIRED,
        idempotencyKey, unlockColumn::execute);
  }
}
