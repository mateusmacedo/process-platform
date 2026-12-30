package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.board.core.application.service.ClearCardParent;
import dev.processplatform.board.core.application.service.SetCardParent;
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
 * O pai do cartão, comando de política (ADR 0037): o {@code If-Match} é
 * opcional, o pai é um cartão do mesmo quadro, e o pai que descende do cartão
 * é recusado, porque fecharia um ciclo.
 */
@APIResponse(responseCode = "400",
    description = "Entrada inválida, o próprio cartão, pai que não é cartão"
        + " do quadro ou Idempotency-Key ausente",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404", description = "Cartão não encontrado",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "409",
    description = "Pai que descende do cartão (ciclo), disputa com outro"
        + " pedido ou chave de idempotência reaproveitada",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "412",
    description = "O cartão mudou desde a leitura do If-Match",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/cards/{cardId}/parent")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class CardParentResource {

  private final SetCardParent setCardParent;
  private final ClearCardParent clearCardParent;
  private final CardCommands commands;

  CardParentResource(SetCardParent setCardParent,
      ClearCardParent clearCardParent, CardCommands commands) {
    this.setCardParent = setCardParent;
    this.clearCardParent = clearCardParent;
    this.commands = commands;
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Cartão sob o pai, com a revisão nova no ETag",
      content = @Content(schema = @Schema(implementation = CardResponse.class)))
  @PUT
  public Uni<RestResponse<CardResponse>> set(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid CardParentRequest request) {
    return commands.run(
        new CardCommands.Addressed(workspaceId, cardId, ifMatch,
            idempotencyKey),
        SetCardParent.REQUIRED,
        target -> setCardParent
            .execute(new SetCardParent.Command(target, request.parent())));
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Cartão sem pai, com a revisão nova no ETag",
      content = @Content(schema = @Schema(implementation = CardResponse.class)))
  @DELETE
  public Uni<RestResponse<CardResponse>> clear(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.run(
        new CardCommands.Addressed(workspaceId, cardId, ifMatch,
            idempotencyKey),
        ClearCardParent.REQUIRED,
        target -> clearCardParent.execute(new ClearCardParent.Command(target)));
  }
}
