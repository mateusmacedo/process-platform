package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.board.core.application.service.ChangeCardType;
import dev.processplatform.board.core.application.service.ClearCardType;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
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
 * O tipo do cartão, comando de política (ADR 0037): o {@code PUT} põe o
 * cartão num tipo do quadro, com os valores dos campos, e o {@code DELETE} o
 * volta ao tipo padrão, sem eles. O {@code If-Match} é opcional.
 */
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404", description = "Cartão não encontrado",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Tag(name = "Cards Resource")
@Path("/v1/workspaces/{workspaceId}/cards/{cardId}/type")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class CardTypeChoiceResource {

  private final ChangeCardType changeCardType;
  private final ClearCardType clearCardType;
  private final Commands commands;
  private final CardReplies replies;

  CardTypeChoiceResource(ChangeCardType changeCardType,
      ClearCardType clearCardType, Commands commands, CardReplies replies) {
    this.changeCardType = changeCardType;
    this.clearCardType = clearCardType;
    this.commands = commands;
    this.replies = replies;
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Cartão no tipo, com os valores dos campos e a revisão"
          + " nova no ETag",
      content = @Content(schema = @Schema(implementation = CardResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Entrada inválida, tipo fora do quadro do cartão ou"
          + " Idempotency-Key ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Disputa com outro pedido ou chave de idempotência"
          + " reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O cartão mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "422",
      description = "Valores que não servem aos campos do tipo, em fields",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PUT
  public Uni<RestResponse<CardResponse>> changeType(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid CardTypeChoiceRequest request) {
    return commands.run(workspaceId, ChangeCardType.REQUIRED, idempotencyKey,
        command -> changeCardType
            .execute(new ChangeCardType.Command(new WorkspaceId(workspaceId),
                new CardId(cardId), request.type(), request.values(),
                Revisions.fromOptionalIfMatch(ifMatch), command))
            .map(view -> CardReplies.reply(Outcome.CHANGED, view)),
        receipt -> replies.replay(workspaceId, receipt));
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Cartão no tipo padrão, sem os valores dos campos, com a"
          + " revisão nova no ETag",
      content = @Content(schema = @Schema(implementation = CardResponse.class)))
  @APIResponse(responseCode = "400",
      description = "If-Match fora do formato ou Idempotency-Key ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Disputa com outro pedido ou chave de idempotência"
          + " reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O cartão mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @DELETE
  public Uni<RestResponse<CardResponse>> clearType(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.run(workspaceId, ClearCardType.REQUIRED, idempotencyKey,
        command -> clearCardType
            .execute(new ClearCardType.Command(new WorkspaceId(workspaceId),
                new CardId(cardId), Revisions.fromOptionalIfMatch(ifMatch),
                command))
            .map(view -> CardReplies.reply(Outcome.CHANGED, view)),
        receipt -> replies.replay(workspaceId, receipt));
  }
}
