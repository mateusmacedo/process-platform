package dev.playground.board.adapters.in.rest;

import com.fasterxml.jackson.databind.JsonNode;
import dev.playground.board.core.application.service.ClearBoardLegacy;
import dev.playground.board.core.application.service.StoreBoardLegacy;
import dev.playground.board.core.domain.model.LegacyField;
import dev.playground.board.persistence.Outcome;
import dev.playground.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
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
import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

/**
 * O campo de transição do quadro, {@code legacyBindings} (ADR 0028), comando
 * de política (ADR 0037): o corpo do {@code PUT} é o objeto JSON que o motor
 * de processos do painel grava, e o serviço o guarda e devolve sem ler, até
 * 256 KB. O {@code If-Match} é opcional.
 */
@APIResponse(responseCode = "400",
    description = "Valor que não é objeto JSON ou Idempotency-Key ausente",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404", description = "Quadro não encontrado",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "409",
    description = "Disputa com outro pedido ou chave de idempotência"
        + " reaproveitada",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "412",
    description = "O quadro mudou desde a leitura do If-Match",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/boards/{boardId}/legacy-bindings")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class BoardLegacyResource {

  private final StoreBoardLegacy storeBoardLegacy;
  private final ClearBoardLegacy clearBoardLegacy;
  private final Commands commands;

  BoardLegacyResource(StoreBoardLegacy storeBoardLegacy,
      ClearBoardLegacy clearBoardLegacy, Commands commands) {
    this.storeBoardLegacy = storeBoardLegacy;
    this.clearBoardLegacy = clearBoardLegacy;
    this.commands = commands;
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Quadro com o legacyBindings, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = BoardResponse.class)))
  @APIResponse(responseCode = "413",
      description = "Valor acima de 256 KB (legacy_field_too_large)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PUT
  public Uni<RestResponse<BoardResponse>> store(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull JsonNode value) {
    return commands.run(workspaceId, idempotencyKey,
        command -> storeBoardLegacy
            .execute(new StoreBoardLegacy.Command(
                BoardsResource.target(workspaceId, boardId, ifMatch, command),
                RawJson.legacyValue(LegacyField.BINDINGS, value)))
            .map(board -> BoardsResource.reply(Outcome.CHANGED, board)),
        BoardsResource::replay);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Quadro sem o legacyBindings, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = BoardResponse.class)))
  @DELETE
  public Uni<RestResponse<BoardResponse>> clear(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.run(workspaceId, idempotencyKey,
        command -> clearBoardLegacy
            .execute(new ClearBoardLegacy.Command(
                BoardsResource.target(workspaceId, boardId, ifMatch, command),
                LegacyField.BINDINGS))
            .map(board -> BoardsResource.reply(Outcome.CHANGED, board)),
        BoardsResource::replay);
  }
}
