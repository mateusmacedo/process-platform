package dev.playground.board.adapters.in.rest;

import com.fasterxml.jackson.databind.JsonNode;
import dev.playground.board.core.application.service.ClearCardLegacy;
import dev.playground.board.core.application.service.StoreCardLegacy;
import dev.playground.board.core.domain.model.LegacyField;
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
 * Os campos de transição do cartão (ADR 0028), comandos de política (ADR
 * 0037): o corpo do {@code PUT} é o objeto JSON que o motor de processos do
 * painel grava, e o serviço o guarda e devolve sem ler, até o teto do campo.
 * O {@code If-Match} é opcional.
 */
@APIResponse(responseCode = "400",
    description = "Valor que não é objeto JSON ou Idempotency-Key ausente",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404", description = "Cartão não encontrado",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "409",
    description = "Cartão arquivado, disputa com outro pedido ou chave de"
        + " idempotência reaproveitada",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "412",
    description = "O cartão mudou desde a leitura do If-Match",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/cards/{cardId}")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class CardLegacyResource {

  private final StoreCardLegacy storeCardLegacy;
  private final ClearCardLegacy clearCardLegacy;
  private final CardCommands commands;

  CardLegacyResource(StoreCardLegacy storeCardLegacy,
      ClearCardLegacy clearCardLegacy, CardCommands commands) {
    this.storeCardLegacy = storeCardLegacy;
    this.clearCardLegacy = clearCardLegacy;
    this.commands = commands;
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Cartão com o legacyProcess, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = CardResponse.class)))
  @APIResponse(responseCode = "413",
      description = "Valor acima de 128 KB (legacy_field_too_large)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PUT
  @Path("/legacy-process")
  public Uni<RestResponse<CardResponse>> storeProcess(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull JsonNode value) {
    return store(new CardCommands.Addressed(workspaceId, cardId, ifMatch,
        idempotencyKey), LegacyField.PROCESS, value);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Cartão sem o legacyProcess, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = CardResponse.class)))
  @DELETE
  @Path("/legacy-process")
  public Uni<RestResponse<CardResponse>> clearProcess(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return clear(new CardCommands.Addressed(workspaceId, cardId, ifMatch,
        idempotencyKey), LegacyField.PROCESS);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Cartão com o legacyStepOf, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = CardResponse.class)))
  @APIResponse(responseCode = "413",
      description = "Valor acima de 4 KB (legacy_field_too_large)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PUT
  @Path("/legacy-step-of")
  public Uni<RestResponse<CardResponse>> storeStepOf(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull JsonNode value) {
    return store(new CardCommands.Addressed(workspaceId, cardId, ifMatch,
        idempotencyKey), LegacyField.STEP_OF, value);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Cartão sem o legacyStepOf, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = CardResponse.class)))
  @DELETE
  @Path("/legacy-step-of")
  public Uni<RestResponse<CardResponse>> clearStepOf(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return clear(new CardCommands.Addressed(workspaceId, cardId, ifMatch,
        idempotencyKey), LegacyField.STEP_OF);
  }

  private Uni<RestResponse<CardResponse>> store(
      CardCommands.Addressed addressed, LegacyField field, JsonNode value) {
    return commands.run(addressed,
        target -> storeCardLegacy.execute(new StoreCardLegacy.Command(target,
            RawJson.legacyValue(field, value))));
  }

  private Uni<RestResponse<CardResponse>> clear(
      CardCommands.Addressed addressed, LegacyField field) {
    return commands.run(addressed, target -> clearCardLegacy
        .execute(new ClearCardLegacy.Command(target, field)));
  }
}
