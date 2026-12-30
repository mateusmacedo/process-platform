package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.board.core.application.service.AddCardRelation;
import dev.processplatform.board.core.application.service.ListCardRelations;
import dev.processplatform.board.core.application.service.RemoveCardRelation;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

/**
 * As relações do cartão com cartões de outros quadros do workspace (ADR
 * 0038), comandos de política (ADR 0037): as duas pontas mudam juntas, o
 * {@code If-Match} é opcional e vale para o cartão da rota, e a leitura traz
 * a outra ponta como está agora.
 */
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404", description = "Cartão não encontrado",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/cards/{cardId}/relations")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class CardRelationsResource {

  private final ListCardRelations listCardRelations;
  private final AddCardRelation addCardRelation;
  private final RemoveCardRelation removeCardRelation;
  private final CardCommands commands;

  CardRelationsResource(ListCardRelations listCardRelations,
      AddCardRelation addCardRelation, RemoveCardRelation removeCardRelation,
      CardCommands commands) {
    this.listCardRelations = listCardRelations;
    this.addCardRelation = addCardRelation;
    this.removeCardRelation = removeCardRelation;
    this.commands = commands;
  }

  @APIResponse(responseCode = "200",
      description = "As relações do cartão, na ordem em que entraram, com o"
          + " cartão e o quadro da outra ponta",
      content = @Content(
          schema = @Schema(implementation = CardRelationsResponse.class)))
  @GET
  public Uni<CardRelationsResponse> list(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId) {
    return listCardRelations
        .execute(new ListCardRelations.Command(new WorkspaceId(workspaceId),
            new CardId(cardId)))
        .map(CardRelationsResponse::of);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "O cartão passou a se relacionar com o da outra ponta,"
          + " que também o lista, com a revisão nova no ETag",
      content = @Content(schema = @Schema(implementation = CardResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Entrada inválida, o próprio cartão, cartão do mesmo"
          + " quadro, que não existe ou de outro workspace, ou"
          + " Idempotency-Key ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Um dos cartões arquivado ou com o máximo de relações,"
          + " disputa com outro pedido ou chave de idempotência reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O cartão mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PUT
  @Path("/{relatedCardId}")
  public Uni<RestResponse<CardResponse>> add(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestPath @NotBlank String relatedCardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.run(
        new CardCommands.Addressed(workspaceId, cardId, ifMatch,
            idempotencyKey),
        AddCardRelation.REQUIRED,
        target -> addCardRelation.execute(new AddCardRelation.Command(target,
            new CardId(relatedCardId))));
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "O cartão e o da outra ponta deixaram de se relacionar,"
          + " com a revisão nova no ETag",
      content = @Content(schema = @Schema(implementation = CardResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Entrada inválida ou Idempotency-Key ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Cartão arquivado, disputa com outro pedido ou chave de"
          + " idempotência reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O cartão mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @DELETE
  @Path("/{relatedCardId}")
  public Uni<RestResponse<CardResponse>> remove(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestPath @NotBlank String relatedCardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.run(
        new CardCommands.Addressed(workspaceId, cardId, ifMatch,
            idempotencyKey),
        RemoveCardRelation.REQUIRED,
        target -> removeCardRelation.execute(new RemoveCardRelation.Command(
            target, new CardId(relatedCardId))));
  }
}
