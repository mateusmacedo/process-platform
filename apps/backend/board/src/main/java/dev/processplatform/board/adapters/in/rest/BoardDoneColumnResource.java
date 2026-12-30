package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.board.core.application.service.ChooseDoneColumn;
import dev.processplatform.board.core.application.service.ClearDoneColumn;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.persistence.Outcome;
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
 * A coluna de conclusão do quadro, comando de política (ADR 0037): o
 * {@code PUT} escolhe a coluna, e o {@code DELETE} deixa o quadro sem ela.
 * O {@code If-Match} é opcional.
 */
@APIResponse(responseCode = "400",
    description = "Entrada inválida ou Idempotency-Key ausente",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Tag(name = "Boards Resource")
@Path("/v1/workspaces/{workspaceId}/boards/{boardId}/done-column")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class BoardDoneColumnResource {

  private final ChooseDoneColumn chooseDoneColumn;
  private final ClearDoneColumn clearDoneColumn;
  private final Commands commands;

  BoardDoneColumnResource(ChooseDoneColumn chooseDoneColumn,
      ClearDoneColumn clearDoneColumn, Commands commands) {
    this.chooseDoneColumn = chooseDoneColumn;
    this.clearDoneColumn = clearDoneColumn;
    this.commands = commands;
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "A coluna de conclusão escolhida, com a revisão nova do"
          + " quadro no ETag",
      content = @Content(
          schema = @Schema(implementation = BoardResponse.class)))
  @APIResponse(responseCode = "404", description = "Não encontrado",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "A coluna tem limite de cartões, ou a chave de"
          + " idempotência já foi usada em outro pedido",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O quadro mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PUT
  public Uni<RestResponse<BoardResponse>> chooseDoneColumn(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid DoneColumnRequest request) {
    return commands.run(workspaceId, ChooseDoneColumn.REQUIRED, idempotencyKey,
        command -> chooseDoneColumn
            .execute(new ChooseDoneColumn.Command(
                BoardsResource.target(workspaceId, boardId, ifMatch, command),
                new ColumnId(request.columnId())))
            .map(board -> BoardsResource.reply(Outcome.CHANGED, board)),
        BoardsResource::replay);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "O quadro sem coluna de conclusão, com a revisão nova no"
          + " ETag",
      content = @Content(
          schema = @Schema(implementation = BoardResponse.class)))
  @APIResponse(responseCode = "404", description = "Não encontrado",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Disputa com outro pedido ou chave de idempotência"
          + " reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O quadro mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @DELETE
  public Uni<RestResponse<BoardResponse>> clearDoneColumn(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.run(workspaceId, ClearDoneColumn.REQUIRED, idempotencyKey,
        command -> clearDoneColumn
            .execute(
                BoardsResource.target(workspaceId, boardId, ifMatch, command))
            .map(board -> BoardsResource.reply(Outcome.CHANGED, board)),
        BoardsResource::replay);
  }
}
