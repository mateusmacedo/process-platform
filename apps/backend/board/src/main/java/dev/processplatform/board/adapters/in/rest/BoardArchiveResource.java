package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;

import dev.processplatform.board.core.application.service.ListArchivedCards;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.constraints.NotBlank;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * O arquivo do quadro: os cartões que foram arquivados, do mais recente ao
 * mais antigo. Os descendentes que saíram com cada um não aparecem; eles
 * voltam na restauração dele ({@code POST .../cards/{cardId}/restore}).
 */
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404", description = "Quadro não encontrado",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/boards/{boardId}/archive")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class BoardArchiveResource {

  private final ListArchivedCards listArchivedCards;

  BoardArchiveResource(ListArchivedCards listArchivedCards) {
    this.listArchivedCards = listArchivedCards;
  }

  @APIResponse(responseCode = "200",
      description = "Página do arquivo do quadro, do arquivamento mais"
          + " recente ao mais antigo",
      content = @Content(
          schema = @Schema(implementation = CardsResponse.class)))
  @APIResponse(responseCode = "400", description = "Cursor inválido",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  public Uni<CardsResponse> list(@RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId, @RestQuery String cursor) {
    return listArchivedCards
        .execute(new ListArchivedCards.Command(new WorkspaceId(workspaceId),
            new BoardId(boardId), cursor))
        .map(CardsResponse::of);
  }
}
