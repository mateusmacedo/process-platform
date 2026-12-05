package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.application.service.CardView;
import dev.playground.board.core.application.service.EditCard;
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
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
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

  CardsResource(ViewCard viewCard, EditCard editCard) {
    this.viewCard = viewCard;
    this.editCard = editCard;
  }

  @APIResponse(responseCode = "200",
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

  @APIResponse(responseCode = "200",
      description = "Cartão alterado, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = CardResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Entrada inválida ou If-Match ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O cartão mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PATCH
  @Path("/{cardId}")
  public Uni<RestResponse<CardResponse>> edit(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @NotNull @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @NotNull @Valid CardChangesRequest request) {
    return editCard
        .execute(new EditCard.Command(new WorkspaceId(workspaceId),
            new CardId(cardId), Revisions.fromIfMatch(ifMatch),
            request.newTitle(), request.newDescription()))
        .map(CardsResource::withRevision);
  }

  private static RestResponse<CardResponse> withRevision(CardView view) {
    return RestResponse.ResponseBuilder.ok(CardResponse.of(view))
        .tag(Revisions.etag(view.card().revision())).build();
  }
}
