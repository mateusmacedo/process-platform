package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.board.core.application.service.CreateCard;
import dev.processplatform.board.core.application.service.ListCards;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.ColumnId;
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
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * NOTE: os cartões de um quadro, coluna por coluna; a leitura e a edição de um
 * cartão ficam em {@link CardsResource}, pelo id dele.
 */
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404", description = "Quadro não encontrado",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/boards/{boardId}/cards")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class BoardCardsResource {

  private final ListCards listCards;
  private final CreateCard createCard;
  private final Commands commands;
  private final CardReplies replies;

  BoardCardsResource(ListCards listCards, CreateCard createCard,
      Commands commands, CardReplies replies) {
    this.listCards = listCards;
    this.createCard = createCard;
    this.commands = commands;
    this.replies = replies;
  }

  @APIResponse(responseCode = "200",
      description = "Página dos cartões da coluna, na ordem dela; com"
          + " query, só os que têm todas as palavras no título ou no código",
      content = @Content(
          schema = @Schema(implementation = CardsResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Coluna ausente, busca longa demais ou cursor inválido",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  public Uni<CardsResponse> list(@RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestQuery @NotBlank String columnId, @RestQuery String query,
      @RestQuery String cursor) {
    return listCards
        .execute(new ListCards.Command(new WorkspaceId(workspaceId),
            new BoardId(boardId), new ColumnId(columnId), query, cursor))
        .map(CardsResponse::of);
  }

  @APIResponse(responseCode = "201", headers = @Header(ref = Revisions.ETAG),
      description = "Cartão criado no fim da coluna, com a revisão no ETag;"
          + " na coluna de gatilho de um vínculo, com a execução reservada em"
          + " runId e startPending verdadeiro",
      content = @Content(schema = @Schema(implementation = CardResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Entrada inválida, coluna de outro quadro ou pai que não"
          + " é cartão do quadro",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Coluna travada (column_locked), coluna cheia sob limite"
          + " rígido (column_wip_limit), coluna protegida por um vínculo do"
          + " tipo do cartão (card_guarded_column, com as ações possíveis em"
          + " error.allowedActions) ou quadro disputado por outros pedidos"
          + " (conflict)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  public Uni<RestResponse<CardResponse>> create(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid CardRequest request) {
    return commands.run(workspaceId, CreateCard.REQUIRED, idempotencyKey,
        command -> createCard
            .execute(new CreateCard.Command(new WorkspaceId(workspaceId),
                new BoardId(boardId), new ColumnId(request.columnId()),
                request.title(), request.description(), request.parent(),
                command))
            .map(view -> CardReplies.reply(Outcome.CREATED, view,
                idempotencyKey)),
        receipt -> replies.replay(workspaceId, receipt, idempotencyKey));
  }
}
