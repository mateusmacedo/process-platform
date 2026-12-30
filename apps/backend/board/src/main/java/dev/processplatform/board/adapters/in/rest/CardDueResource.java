package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.board.core.application.service.ClearCardDue;
import dev.processplatform.board.core.application.service.CompleteCardDue;
import dev.processplatform.board.core.application.service.ReopenCardDue;
import dev.processplatform.board.core.application.service.SetCardDue;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

/**
 * O prazo do cartão, comandos de política (ADR 0037): o {@code If-Match} é
 * opcional, e o comando que não muda nada responde {@code 200} sem gravar.
 */
@APIResponse(responseCode = "400",
    description = "Entrada inválida ou Idempotency-Key ausente",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404", description = "Cartão não encontrado",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "409",
    description = "Disputa com outro pedido ou chave de idempotência"
        + " reaproveitada",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "412",
    description = "O cartão mudou desde a leitura do If-Match",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/cards/{cardId}/due")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class CardDueResource {

  private final SetCardDue setCardDue;
  private final ClearCardDue clearCardDue;
  private final CompleteCardDue completeCardDue;
  private final ReopenCardDue reopenCardDue;
  private final CardCommands commands;

  CardDueResource(SetCardDue setCardDue, ClearCardDue clearCardDue,
      CompleteCardDue completeCardDue, ReopenCardDue reopenCardDue,
      CardCommands commands) {
    this.setCardDue = setCardDue;
    this.clearCardDue = clearCardDue;
    this.completeCardDue = completeCardDue;
    this.reopenCardDue = reopenCardDue;
    this.commands = commands;
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Prazo na data pedida, com a revisão nova no ETag",
      content = @Content(schema = @Schema(implementation = CardResponse.class)))
  @PUT
  public Uni<RestResponse<CardResponse>> schedule(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid CardDueRequest request) {
    return commands.run(
        new CardCommands.Addressed(workspaceId, cardId, ifMatch,
            idempotencyKey),
        SetCardDue.REQUIRED,
        target -> setCardDue
            .execute(new SetCardDue.Command(target, request.toDate())));
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Cartão sem prazo, com a revisão nova no ETag",
      content = @Content(schema = @Schema(implementation = CardResponse.class)))
  @DELETE
  public Uni<RestResponse<CardResponse>> clear(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.run(new CardCommands.Addressed(workspaceId, cardId,
        ifMatch, idempotencyKey), ClearCardDue.REQUIRED, clearCardDue::execute);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Prazo cumprido, com a revisão nova no ETag",
      content = @Content(schema = @Schema(implementation = CardResponse.class)))
  @POST
  @Path("/complete")
  public Uni<RestResponse<CardResponse>> complete(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.run(new CardCommands.Addressed(workspaceId, cardId,
        ifMatch, idempotencyKey), CompleteCardDue.REQUIRED,
        completeCardDue::execute);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Prazo de novo em aberto, com a revisão nova no ETag",
      content = @Content(schema = @Schema(implementation = CardResponse.class)))
  @POST
  @Path("/reopen")
  public Uni<RestResponse<CardResponse>> reopen(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.run(new CardCommands.Addressed(workspaceId, cardId,
        ifMatch, idempotencyKey), ReopenCardDue.REQUIRED,
        reopenCardDue::execute);
  }
}
