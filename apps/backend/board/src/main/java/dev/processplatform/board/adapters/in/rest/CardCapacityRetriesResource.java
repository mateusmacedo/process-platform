package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.board.core.application.service.RetryCapacityWait;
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
 * A nova tentativa da espera por vaga vencida do cartão (ADR 0042): a espera
 * volta ao fim da fila da coluna do marco, com o prazo novo. O
 * {@code If-Match} é opcional.
 */
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404", description = "Cartão não encontrado",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Tag(name = "Cards Resource")
@Path("/v1/workspaces/{workspaceId}/cards/{cardId}/capacity-retries")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class CardCapacityRetriesResource {

  private final RetryCapacityWait retryCapacityWait;
  private final CardCommands cardCommands;

  CardCapacityRetriesResource(RetryCapacityWait retryCapacityWait,
      CardCommands cardCommands) {
    this.retryCapacityWait = retryCapacityWait;
    this.cardCommands = cardCommands;
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "O cartão com a espera de volta à fila"
          + " (capacityWait.state waiting) e o prazo novo, com a revisão nova"
          + " no ETag",
      content = @Content(schema = @Schema(implementation = CardResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Entrada inválida ou Idempotency-Key ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "O cartão não tem espera por vaga vencida"
          + " (capacity_wait_not_expired), está arquivado, disputa com outro"
          + " pedido ou chave de idempotência reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O cartão mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  public Uni<RestResponse<CardResponse>> retry(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return cardCommands.run(
        new CardCommands.Addressed(workspaceId, cardId, ifMatch,
            idempotencyKey),
        RetryCapacityWait.REQUIRED,
        target -> retryCapacityWait
            .execute(new RetryCapacityWait.Command(target)));
  }
}
