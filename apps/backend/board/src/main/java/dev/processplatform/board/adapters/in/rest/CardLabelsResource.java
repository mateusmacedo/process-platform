package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.board.core.application.service.AddCardLabel;
import dev.processplatform.board.core.application.service.RemoveCardLabel;
import dev.processplatform.board.core.domain.model.LabelId;
import dev.processplatform.rest.errors.ErrorResponse;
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

/**
 * As etiquetas do cartão, comandos de política (ADR 0037): o
 * {@code If-Match} é opcional, e a etiqueta precisa ser do catálogo do quadro
 * do cartão.
 */
@APIResponse(responseCode = "400",
    description = "Entrada inválida, etiqueta fora do catálogo do quadro ou"
        + " Idempotency-Key ausente",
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
@Path("/v1/workspaces/{workspaceId}/cards/{cardId}/labels")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class CardLabelsResource {

  private final AddCardLabel addCardLabel;
  private final RemoveCardLabel removeCardLabel;
  private final CardCommands commands;

  CardLabelsResource(AddCardLabel addCardLabel,
      RemoveCardLabel removeCardLabel, CardCommands commands) {
    this.addCardLabel = addCardLabel;
    this.removeCardLabel = removeCardLabel;
    this.commands = commands;
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Etiqueta no cartão, com a revisão nova no ETag",
      content = @Content(schema = @Schema(implementation = CardResponse.class)))
  @PUT
  @Path("/{labelId}")
  public Uni<RestResponse<CardResponse>> add(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId, @RestPath @NotBlank String labelId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.run(
        new CardCommands.Addressed(workspaceId, cardId, ifMatch,
            idempotencyKey),
        AddCardLabel.REQUIRED,
        target -> addCardLabel.execute(
            new AddCardLabel.Command(target, new LabelId(labelId))));
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Etiqueta fora do cartão, com a revisão nova no ETag",
      content = @Content(schema = @Schema(implementation = CardResponse.class)))
  @DELETE
  @Path("/{labelId}")
  public Uni<RestResponse<CardResponse>> remove(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId, @RestPath @NotBlank String labelId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.run(
        new CardCommands.Addressed(workspaceId, cardId, ifMatch,
            idempotencyKey),
        RemoveCardLabel.REQUIRED,
        target -> removeCardLabel.execute(
            new RemoveCardLabel.Command(target, new LabelId(labelId))));
  }
}
