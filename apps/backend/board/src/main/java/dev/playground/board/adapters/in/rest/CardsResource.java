package dev.playground.board.adapters.in.rest;

import dev.playground.board.persistence.Outcome;
import dev.playground.board.core.application.service.ArchiveCard;
import dev.playground.board.core.application.service.CardView;
import dev.playground.board.core.application.service.ChangeCardType;
import dev.playground.board.core.application.service.ClearCardType;
import dev.playground.board.core.application.service.CopyCard;
import dev.playground.board.core.application.service.EditCard;
import dev.playground.board.core.application.service.MoveCard;
import dev.playground.board.core.application.service.RestoreCard;
import dev.playground.board.core.application.service.ViewCard;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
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
 * NOTE: o cartão pelo id, no workspace da rota; o de outro workspace responde
 * {@code 404}, sem revelar que existe.
 */
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404", description = "Cartão não encontrado",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/cards")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class CardsResource {

  private final ViewCard viewCard;
  private final EditCard editCard;
  private final MoveCard moveCard;
  private final ChangeCardType changeCardType;
  private final ClearCardType clearCardType;
  private final ArchiveCard archiveCard;
  private final RestoreCard restoreCard;
  private final CopyCard copyCard;
  private final Commands commands;
  private final CardCommands cardCommands;
  private final CardReplies replies;

  CardsResource(ViewCard viewCard, EditCard editCard, MoveCard moveCard,
      ChangeCardType changeCardType, ClearCardType clearCardType,
      ArchiveCard archiveCard, RestoreCard restoreCard, CopyCard copyCard,
      Commands commands, CardCommands cardCommands, CardReplies replies) {
    this.commands = commands;
    this.cardCommands = cardCommands;
    this.replies = replies;
    this.archiveCard = archiveCard;
    this.restoreCard = restoreCard;
    this.copyCard = copyCard;
    this.viewCard = viewCard;
    this.editCard = editCard;
    this.moveCard = moveCard;
    this.changeCardType = changeCardType;
    this.clearCardType = clearCardType;
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "O cartão, com a revisão no ETag",
      content = @Content(
          schema = @Schema(implementation = CardResponse.class)))
  @GET
  @Path("/{cardId}")
  public Uni<RestResponse<CardResponse>> view(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId) {
    return viewCard
        .execute(new ViewCard.Command(new WorkspaceId(workspaceId),
            new CardId(cardId)))
        .map(CardsResource::withRevision);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Cartão alterado, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = CardResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Entrada inválida ou If-Match ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "A chave de idempotência já foi usada em outro pedido",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O cartão mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "422",
      description = "Valores que não servem aos campos do tipo do cartão,"
          + " em fields",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PATCH
  @Path("/{cardId}")
  public Uni<RestResponse<CardResponse>> edit(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @NotNull @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid CardChangesRequest request) {
    return commands.run(workspaceId, idempotencyKey,
        command -> editCard
            .execute(new EditCard.Command(new WorkspaceId(workspaceId),
                new CardId(cardId), Revisions.fromIfMatch(ifMatch),
                request.newTitle(), request.newDescription(),
                request.newFields(), command))
            .map(view -> CardReplies.reply(Outcome.CHANGED, view)),
        receipt -> replies.replay(workspaceId, receipt));
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Cartão no lugar novo, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = CardResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Entrada inválida, coluna ou cartão de referência fora do"
          + " quadro, ou Idempotency-Key ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Coluna travada, limite rígido cheio, entrada na coluna"
          + " de conclusão segura por uma regra do quadro (card_blocked),"
          + " disputa com outro pedido ou chave de idempotência reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O cartão mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Path("/{cardId}/moves")
  public Uni<RestResponse<CardResponse>> move(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid CardMoveRequest request) {
    return commands.run(workspaceId, idempotencyKey,
        command -> moveCard
            .execute(new MoveCard.Command(new WorkspaceId(workspaceId),
                new CardId(cardId), request.target(), request.before(),
                Revisions.fromOptionalIfMatch(ifMatch), command))
            .map(view -> CardReplies.reply(Outcome.CHANGED, view)),
        receipt -> replies.replay(workspaceId, receipt));
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Cartão arquivado com os descendentes que estavam nas"
          + " colunas, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = CardResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Entrada inválida ou Idempotency-Key ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Cartão já arquivado, descendentes demais para uma"
          + " transação, coluna travada (column_locked), disputa com outro"
          + " pedido ou chave de idempotência reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O cartão mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Path("/{cardId}/archive")
  public Uni<RestResponse<CardResponse>> archive(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return cardCommands.run(
        new CardCommands.Addressed(workspaceId, cardId, ifMatch,
            idempotencyKey),
        target -> archiveCard.execute(new ArchiveCard.Command(target)));
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Cartão restaurado com os descendentes que saíram com"
          + " ele, cada um no fim da coluna de onde saiu, com a revisão nova"
          + " no ETag",
      content = @Content(
          schema = @Schema(implementation = CardResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Entrada inválida ou Idempotency-Key ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Cartão que não está arquivado ou que saiu junto com"
          + " outro, coluna travada (column_locked), coluna cheia sob limite"
          + " rígido (column_wip_limit), disputa com outro pedido ou chave de"
          + " idempotência reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O cartão mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Path("/{cardId}/restore")
  public Uni<RestResponse<CardResponse>> restore(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return cardCommands.run(
        new CardCommands.Addressed(workspaceId, cardId, ifMatch,
            idempotencyKey),
        target -> restoreCard.execute(new RestoreCard.Command(target)));
  }

  @APIResponse(responseCode = "201", headers = @Header(ref = Revisions.ETAG),
      description = "Cópia do cartão, com os descendentes copiados logo"
          + " abaixo dos originais, com a revisão no ETag",
      content = @Content(
          schema = @Schema(implementation = CardResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Entrada inválida ou Idempotency-Key ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Cartão arquivado, descendentes demais para uma"
          + " transação, coluna travada (column_locked), coluna cheia sob"
          + " limite rígido (column_wip_limit), disputa com outro pedido ou"
          + " chave de idempotência reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O cartão mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Path("/{cardId}/copies")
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
        target -> copyCard.execute(new CopyCard.Command(target)));
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Cartão no tipo, com os valores dos campos e a revisão"
          + " nova no ETag",
      content = @Content(
          schema = @Schema(implementation = CardResponse.class)))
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
  @Path("/{cardId}/type")
  public Uni<RestResponse<CardResponse>> changeType(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid CardTypeChoiceRequest request) {
    return commands.run(workspaceId, idempotencyKey,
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
      content = @Content(
          schema = @Schema(implementation = CardResponse.class)))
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
  @Path("/{cardId}/type")
  public Uni<RestResponse<CardResponse>> clearType(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.run(workspaceId, idempotencyKey,
        command -> clearCardType
            .execute(new ClearCardType.Command(new WorkspaceId(workspaceId),
                new CardId(cardId), Revisions.fromOptionalIfMatch(ifMatch),
                command))
            .map(view -> CardReplies.reply(Outcome.CHANGED, view)),
        receipt -> replies.replay(workspaceId, receipt));
  }

  private static RestResponse<CardResponse> withRevision(CardView view) {
    return RestResponse.ResponseBuilder.ok(CardResponse.of(view))
        .tag(Revisions.etag(view.card().revision())).build();
  }
}
