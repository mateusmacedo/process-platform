package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.board.core.application.service.CardView;
import dev.processplatform.board.core.application.service.StartCardRun;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * O início manual da execução no cartão (ADR 0040): reserva a execução e
 * grava o pedido de início ao {@code run}, que a inicia depois; o
 * {@code Location} aponta a execução na API do {@code run}, que responde
 * {@code 404} enquanto o início está pendente.
 */
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404", description = "Cartão não encontrado",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Tag(name = "Cards Resource")
@Path("/v1/workspaces/{workspaceId}/cards/{cardId}/runs")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class CardRunsResource {

  /**
   * O cabeçalho do caminho da execução, declarado uma vez em
   * {@code components.headers} do {@code META-INF/openapi.yaml}; o caminho é
   * relativo, porque a execução mora na API do {@code run}, e não na do
   * {@code board}.
   */
  static final String LOCATION = "Location";

  private final StartCardRun startCardRun;
  private final Commands commands;
  private final CardReplies replies;

  CardRunsResource(StartCardRun startCardRun, Commands commands,
      CardReplies replies) {
    this.startCardRun = startCardRun;
    this.commands = commands;
    this.replies = replies;
  }

  @APIResponse(responseCode = "202", headers = {
      @Header(ref = Revisions.ETAG),
      @Header(ref = CardRunsResource.LOCATION)},
      description = "O cartão com a execução reservada em runId e"
          + " startPending verdadeiro, e a revisão nova no ETag",
      content = @Content(schema = @Schema(implementation = CardResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Entrada inválida ou Idempotency-Key ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "O cartão já tem uma execução em curso"
          + " (card_has_active_run), está arquivado, disputa com outro pedido"
          + " ou chave de idempotência reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "422",
      description = "O quadro não tem o vínculo, ou ele não vale para o tipo"
          + " do cartão (binding_invalid)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  public Uni<RestResponse<CardResponse>> start(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid CardRunRequest request) {
    return commands.run(workspaceId, StartCardRun.REQUIRED, idempotencyKey,
        command -> startCardRun
            .execute(new StartCardRun.Command(new WorkspaceId(workspaceId),
                new CardId(cardId), request.binding(), command))
            .map(view -> accepted(workspaceId, view, idempotencyKey)),
        receipt -> replies.viewOf(workspaceId, receipt)
            .map(view -> accepted(workspaceId, view, idempotencyKey)));
  }

  private static RestResponse<CardResponse> accepted(String workspaceId,
      CardView view, String idempotencyKey) {
    String runId = view.card().run().orElseThrow().run().value();
    return RestResponse.ResponseBuilder
        .create(RestResponse.Status.ACCEPTED,
            CardResponse.of(view, idempotencyKey))
        .header(LOCATION, "/v1/workspaces/" + workspaceId + "/runs/" + runId)
        .tag(Revisions.toEtag(view.card().revision())).build();
  }
}
