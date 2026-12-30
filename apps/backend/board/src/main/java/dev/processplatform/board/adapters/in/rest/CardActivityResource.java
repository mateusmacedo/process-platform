package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;

import dev.processplatform.board.core.application.service.ListCardActivity;
import dev.processplatform.board.core.domain.model.CardId;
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
 * O histórico do cartão (ADR 0037): os fatos de cartão que cada comando grava
 * na mesma transação, com o autor, o instante, a correlação e a causa. O
 * cartão arquivado continua com o histórico.
 */
@Path("/v1/workspaces/{workspaceId}/cards/{cardId}/activity")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class CardActivityResource {

  private final ListCardActivity listCardActivity;

  CardActivityResource(ListCardActivity listCardActivity) {
    this.listCardActivity = listCardActivity;
  }

  @APIResponse(responseCode = "200",
      description = "Página do histórico, do registro mais recente ao mais"
          + " antigo",
      content = @Content(
          schema = @Schema(implementation = CardActivityResponse.class)))
  @APIResponse(responseCode = "400", description = "Cursor inválido",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Cartão não encontrado",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "500", description = "Erro interno",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  public Uni<CardActivityResponse> list(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId, @RestQuery String cursor) {
    return listCardActivity
        .execute(new ListCardActivity.Command(new WorkspaceId(workspaceId),
            new CardId(cardId), cursor))
        .map(CardActivityResponse::of);
  }
}
