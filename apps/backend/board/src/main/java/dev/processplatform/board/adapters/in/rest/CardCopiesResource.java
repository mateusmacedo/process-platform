package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.board.core.application.service.CopyCard;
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
 * As cópias do cartão (ADR 0037): a cópia leva os descendentes, logo abaixo
 * dos originais, e responde a cópia da raiz. O {@code If-Match} é opcional.
 */
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404", description = "Cartão não encontrado",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Tag(name = "Cards Resource")
@Path("/v1/workspaces/{workspaceId}/cards/{cardId}/copies")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class CardCopiesResource {

  private final CopyCard copyCard;
  private final CardCommands cardCommands;

  CardCopiesResource(CopyCard copyCard, CardCommands cardCommands) {
    this.copyCard = copyCard;
    this.cardCommands = cardCommands;
  }

  @APIResponse(responseCode = "201", headers = @Header(ref = Revisions.ETAG),
      description = "Cópia do cartão, com os descendentes copiados logo"
          + " abaixo dos originais, com a revisão no ETag",
      content = @Content(schema = @Schema(implementation = CardResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Entrada inválida ou Idempotency-Key ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Cartão arquivado, descendentes demais para uma"
          + " transação, coluna travada (column_locked), coluna cheia sob"
          + " limite rígido (column_wip_limit), cópia que cairia numa coluna"
          + " protegida por um vínculo do tipo dela (card_guarded_column, com"
          + " as ações possíveis em error.allowedActions), disputa com outro"
          + " pedido ou chave de idempotência reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O cartão mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  public Uni<RestResponse<CardResponse>> copy(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return cardCommands.create(
        new CardCommands.Addressed(workspaceId, cardId, ifMatch,
            idempotencyKey),
        CopyCard.REQUIRED,
        target -> copyCard.execute(new CopyCard.Command(target)));
  }
}
