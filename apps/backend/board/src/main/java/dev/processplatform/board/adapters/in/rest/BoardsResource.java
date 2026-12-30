package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.board.core.application.service.BoardTarget;
import dev.processplatform.board.core.application.service.CreateBoard;
import dev.processplatform.board.core.application.service.DeleteBoard;
import dev.processplatform.board.core.application.service.EditBoard;
import dev.processplatform.board.core.application.service.ListBoards;
import dev.processplatform.board.core.application.service.ViewBoard;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CommandRequest;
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
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

/**
 * NOTE: quem pode ler, criar, alterar e excluir quadros é decidido pelo
 * núcleo, com as permissões que o {@code access} dá à pessoa no workspace. Toda
 * escrita exige {@code Idempotency-Key} ({@link Commands}); o {@code PATCH}
 * muda só o texto do quadro, e as políticas têm as rotas de comando delas
 * (ADR 0037), com o {@code If-Match} opcional: a coluna de conclusão em
 * {@link BoardDoneColumnResource} e as regras em {@link BoardRulesResource}.
 */
@APIResponse(responseCode = "400",
    description = "Entrada inválida ou Idempotency-Key ausente",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/boards")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class BoardsResource {

  private final ListBoards listBoards;
  private final CreateBoard createBoard;
  private final ViewBoard viewBoard;
  private final EditBoard editBoard;
  private final DeleteBoard deleteBoard;
  private final Commands commands;

  BoardsResource(ListBoards listBoards, CreateBoard createBoard,
      ViewBoard viewBoard, EditBoard editBoard, DeleteBoard deleteBoard,
      Commands commands) {
    this.listBoards = listBoards;
    this.createBoard = createBoard;
    this.viewBoard = viewBoard;
    this.editBoard = editBoard;
    this.deleteBoard = deleteBoard;
    this.commands = commands;
  }

  @APIResponse(responseCode = "200",
      description = "Página dos quadros do workspace, por nome",
      content = @Content(
          schema = @Schema(implementation = BoardsResponse.class)))
  @GET
  public Uni<BoardsResponse> list(@RestPath @NotBlank String workspaceId,
      @RestQuery String cursor) {
    return listBoards
        .execute(new ListBoards.Command(new WorkspaceId(workspaceId), cursor))
        .map(BoardsResponse::of);
  }

  @APIResponse(responseCode = "201", headers = @Header(ref = Revisions.ETAG),
      description = "Quadro criado, com a revisão no ETag",
      content = @Content(
          schema = @Schema(implementation = BoardResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Outro quadro do workspace já tem o nome, ou a chave de"
          + " idempotência já foi usada em outro pedido",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  public Uni<RestResponse<BoardResponse>> create(
      @RestPath @NotBlank String workspaceId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid BoardRequest request) {
    return commands.run(workspaceId, CreateBoard.REQUIRED, idempotencyKey,
        command -> createBoard
            .execute(new CreateBoard.Command(new WorkspaceId(workspaceId),
                request.name(), request.prefix(), command))
            .map(board -> reply(Outcome.CREATED, board)),
        BoardsResource::replay);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "O quadro, com as colunas e os tipos de cartão, e a"
          + " revisão no ETag",
      content = @Content(
          schema = @Schema(implementation = BoardDetailsResponse.class)))
  @APIResponse(responseCode = "404", description = "Não encontrado",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  @Path("/{boardId}")
  public Uni<RestResponse<BoardDetailsResponse>> view(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId) {
    return viewBoard
        .execute(new ViewBoard.Command(new WorkspaceId(workspaceId),
            new BoardId(boardId)))
        .map(view -> RestResponse.ResponseBuilder
            .ok(BoardDetailsResponse.of(view))
            .tag(Revisions.toEtag(view.board().revision())).build());
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Quadro alterado, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = BoardResponse.class)))
  @APIResponse(responseCode = "404", description = "Não encontrado",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Outro quadro do workspace já tem o nome, ou a chave de"
          + " idempotência já foi usada em outro pedido",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O quadro mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PATCH
  @Path("/{boardId}")
  public Uni<RestResponse<BoardResponse>> edit(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestHeader(HttpHeaders.IF_MATCH) @NotNull @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid BoardChangesRequest request) {
    return commands.run(workspaceId, EditBoard.REQUIRED, idempotencyKey,
        command -> editBoard
            .execute(new EditBoard.Command(new WorkspaceId(workspaceId),
                new BoardId(boardId), Revisions.fromIfMatch(ifMatch),
                request.newName(), request.newCodePrefix(), command))
            .map(board -> reply(Outcome.CHANGED, board)),
        BoardsResource::replay);
  }

  @APIResponse(responseCode = "204", description = "Quadro excluído")
  @APIResponse(responseCode = "404", description = "Não encontrado",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "O quadro ainda tem cartões (board_has_cards) ou um"
          + " vínculo por evento em uso (conflict), ou a chave de idempotência"
          + " já foi usada em outro pedido",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O quadro mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @DELETE
  @Path("/{boardId}")
  public Uni<Void> delete(@RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestHeader(HttpHeaders.IF_MATCH) @NotNull @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.run(workspaceId, DeleteBoard.REQUIRED, idempotencyKey,
        command -> deleteBoard.execute(new DeleteBoard.Command(
            new WorkspaceId(workspaceId), new BoardId(boardId),
            Revisions.fromIfMatch(ifMatch), command)),
        receipt -> Uni.createFrom().voidItem());
  }

  static BoardTarget target(String workspaceId, String boardId,
      String ifMatch, CommandRequest command) {
    return new BoardTarget(new WorkspaceId(workspaceId), new BoardId(boardId),
        Revisions.fromOptionalIfMatch(ifMatch), command);
  }

  static Uni<RestResponse<BoardResponse>> replay(Receipt receipt) {
    return Uni.createFrom()
        .item(reply(receipt.outcome(), receipt.result(Board.class)));
  }

  static RestResponse<BoardResponse> reply(Outcome outcome,
      Board board) {
    RestResponse.Status status = outcome == Outcome.CREATED
        ? RestResponse.Status.CREATED
        : RestResponse.Status.OK;
    return RestResponse.ResponseBuilder
        .create(status, BoardResponse.of(board))
        .tag(Revisions.toEtag(board.revision())).build();
  }
}
