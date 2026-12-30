package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.board.core.application.service.AddBoardLabel;
import dev.processplatform.board.core.application.service.BoardLabelView;
import dev.processplatform.board.core.application.service.EditBoardLabel;
import dev.processplatform.board.core.application.service.RemoveBoardLabel;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.LabelId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.persistence.Outcome;
import dev.processplatform.board.persistence.Receipt;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

/**
 * O catálogo de etiquetas do quadro. NOTE: a etiqueta mora no quadro, e a
 * revisão que vai no {@code ETag} e volta no {@code If-Match} é a do quadro;
 * a leitura do catálogo é a do quadro ({@code labels}).
 */
@APIResponse(responseCode = "400",
    description = "Entrada inválida, If-Match ou Idempotency-Key ausente",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404",
    description = "Quadro ou etiqueta não encontrados",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/boards/{boardId}/labels")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class BoardLabelsResource {

  private final AddBoardLabel addBoardLabel;
  private final EditBoardLabel editBoardLabel;
  private final RemoveBoardLabel removeBoardLabel;
  private final Commands commands;

  BoardLabelsResource(AddBoardLabel addBoardLabel,
      EditBoardLabel editBoardLabel, RemoveBoardLabel removeBoardLabel,
      Commands commands) {
    this.addBoardLabel = addBoardLabel;
    this.editBoardLabel = editBoardLabel;
    this.removeBoardLabel = removeBoardLabel;
    this.commands = commands;
  }

  @APIResponse(responseCode = "201", headers = @Header(ref = Revisions.ETAG),
      description = "Etiqueta no fim do catálogo, com a revisão nova do quadro"
          + " no ETag",
      content = @Content(
          schema = @Schema(implementation = BoardLabelResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Nome de outra etiqueta, catálogo cheio, disputa com outro"
          + " pedido ou chave de idempotência reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  public Uni<RestResponse<BoardLabelResponse>> add(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid BoardLabelRequest request) {
    return commands.run(workspaceId, AddBoardLabel.REQUIRED, idempotencyKey,
        command -> addBoardLabel
            .execute(new AddBoardLabel.Command(new WorkspaceId(workspaceId),
                new BoardId(boardId), request.name(), request.toColor(),
                command))
            .map(view -> reply(Outcome.CREATED, view)),
        receipt -> replayNamed(receipt, request.name()));
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Etiqueta alterada, com a revisão nova do quadro no ETag",
      content = @Content(
          schema = @Schema(implementation = BoardLabelResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Nome de outra etiqueta ou chave de idempotência"
          + " reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O quadro mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PATCH
  @Path("/{labelId}")
  public Uni<RestResponse<BoardLabelResponse>> edit(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId, @RestPath @NotBlank String labelId,
      @RestHeader(HttpHeaders.IF_MATCH) @NotNull @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid BoardLabelChangesRequest request) {
    LabelId label = new LabelId(labelId);
    return commands.run(workspaceId, EditBoardLabel.REQUIRED, idempotencyKey,
        command -> editBoardLabel
            .execute(new EditBoardLabel.Command(new WorkspaceId(workspaceId),
                new BoardId(boardId), label, Revisions.fromIfMatch(ifMatch),
                request.newName(), request.newColor(), command))
            .map(view -> reply(Outcome.CHANGED, view)),
        receipt -> replayOf(receipt, label));
  }

  @APIResponse(responseCode = "204", headers = @Header(ref = Revisions.ETAG),
      description = "Etiqueta fora do catálogo, com a revisão nova do quadro"
          + " no ETag")
  @APIResponse(responseCode = "409",
      description = "Chave de idempotência reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O quadro mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @DELETE
  @Path("/{labelId}")
  public Uni<RestResponse<Void>> remove(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId, @RestPath @NotBlank String labelId,
      @RestHeader(HttpHeaders.IF_MATCH) @NotNull @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.run(workspaceId, RemoveBoardLabel.REQUIRED, idempotencyKey,
        command -> removeBoardLabel
            .execute(new RemoveBoardLabel.Command(new WorkspaceId(workspaceId),
                new BoardId(boardId), new LabelId(labelId),
                Revisions.fromIfMatch(ifMatch), command))
            .map(BoardLabelsResource::removed),
        receipt -> Uni.createFrom()
            .item(removed(receipt.result(Board.class))));
  }

  /**
   * WHY: o recibo guarda o quadro como a criação o gravou, com o desfecho da
   * gravação do quadro; a etiqueta criada é a do nome pedido, que é único no
   * catálogo, e a repetição responde {@code 201}, como a primeira.
   */
  private static Uni<RestResponse<BoardLabelResponse>> replayNamed(
      Receipt receipt, String name) {
    Board board = receipt.result(Board.class);
    return Uni.createFrom().item(reply(Outcome.CREATED,
        new BoardLabelView(board, board.labels().named(name).orElseThrow())));
  }

  private static Uni<RestResponse<BoardLabelResponse>> replayOf(
      Receipt receipt, LabelId label) {
    Board board = receipt.result(Board.class);
    return Uni.createFrom().item(reply(receipt.outcome(),
        new BoardLabelView(board, board.labels().require(label))));
  }

  private static RestResponse<BoardLabelResponse> reply(Outcome outcome,
      BoardLabelView view) {
    RestResponse.Status status = outcome == Outcome.CREATED
        ? RestResponse.Status.CREATED
        : RestResponse.Status.OK;
    return RestResponse.ResponseBuilder
        .create(status, BoardLabelResponse.of(view))
        .tag(Revisions.toEtag(view.board().revision())).build();
  }

  private static RestResponse<Void> removed(Board board) {
    return RestResponse.ResponseBuilder.<Void>noContent()
        .tag(Revisions.toEtag(board.revision())).build();
  }
}
