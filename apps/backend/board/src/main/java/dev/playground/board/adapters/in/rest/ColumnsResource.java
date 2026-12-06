package dev.playground.board.adapters.in.rest;

import dev.playground.board.persistence.Outcome;
import dev.playground.board.persistence.Receipt;
import dev.playground.board.core.application.service.AddColumn;
import dev.playground.board.core.application.service.ColumnTarget;
import dev.playground.board.core.application.service.EditColumn;
import dev.playground.board.core.application.service.HideColumn;
import dev.playground.board.core.application.service.LockColumn;
import dev.playground.board.core.application.service.RemoveColumn;
import dev.playground.board.core.application.service.RemoveWipLimit;
import dev.playground.board.core.application.service.RepositionColumn;
import dev.playground.board.core.application.service.SetWipLimit;
import dev.playground.board.core.application.service.ShowColumn;
import dev.playground.board.core.application.service.UnlockColumn;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.ColumnId;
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
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import java.util.function.Function;
import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

/**
 * NOTE: as colunas saem na leitura do quadro, na ordem da tela; aqui ficam só
 * os comandos, todos com {@code boards:update} e {@code Idempotency-Key}
 * ({@link Commands}). O {@code PATCH} muda só o nome; lugar, limite, trava e
 * visibilidade têm as rotas de comando deles (ADR 0037), com o
 * {@code If-Match} opcional.
 */
@APIResponse(responseCode = "400",
    description = "Entrada inválida ou Idempotency-Key ausente",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404", description = "Não encontrado",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "409",
    description = "A regra da coluna ou do quadro recusa o comando, ou a chave"
        + " de idempotência já foi usada em outro pedido",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "412",
    description = "A coluna mudou desde a leitura do If-Match",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/boards/{boardId}/columns")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class ColumnsResource {

  private final AddColumn addColumn;
  private final EditColumn editColumn;
  private final RemoveColumn removeColumn;
  private final RepositionColumn repositionColumn;
  private final SetWipLimit setWipLimit;
  private final RemoveWipLimit removeWipLimit;
  private final LockColumn lockColumn;
  private final UnlockColumn unlockColumn;
  private final HideColumn hideColumn;
  private final ShowColumn showColumn;
  private final Commands commands;

  ColumnsResource(AddColumn addColumn, EditColumn editColumn,
      RemoveColumn removeColumn, RepositionColumn repositionColumn,
      SetWipLimit setWipLimit, RemoveWipLimit removeWipLimit,
      LockColumn lockColumn, UnlockColumn unlockColumn,
      HideColumn hideColumn, ShowColumn showColumn, Commands commands) {
    this.addColumn = addColumn;
    this.editColumn = editColumn;
    this.removeColumn = removeColumn;
    this.repositionColumn = repositionColumn;
    this.setWipLimit = setWipLimit;
    this.removeWipLimit = removeWipLimit;
    this.lockColumn = lockColumn;
    this.unlockColumn = unlockColumn;
    this.hideColumn = hideColumn;
    this.showColumn = showColumn;
    this.commands = commands;
  }

  @APIResponse(responseCode = "201", headers = @Header(ref = Revisions.ETAG),
      description = "Coluna acrescentada no fim do quadro, com a revisão no"
          + " ETag",
      content = @Content(
          schema = @Schema(implementation = ColumnResponse.class)))
  @POST
  public Uni<RestResponse<ColumnResponse>> add(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid ColumnRequest request) {
    return commands.run(workspaceId, idempotencyKey,
        command -> addColumn
            .execute(new AddColumn.Command(new WorkspaceId(workspaceId),
                new BoardId(boardId), request.name(), command))
            .map(column -> reply(Outcome.CREATED, column)),
        ColumnsResource::replay);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Coluna renomeada, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = ColumnResponse.class)))
  @PATCH
  @Path("/{columnId}")
  public Uni<RestResponse<ColumnResponse>> edit(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestPath @NotBlank String columnId,
      @RestHeader(HttpHeaders.IF_MATCH) @NotNull @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid ColumnChangesRequest request) {
    return commands.run(workspaceId, idempotencyKey,
        command -> editColumn
            .execute(new EditColumn.Command(new WorkspaceId(workspaceId),
                new BoardId(boardId), new ColumnId(columnId),
                Revisions.fromIfMatch(ifMatch), request.newName(), command))
            .map(column -> reply(Outcome.CHANGED, column)),
        ColumnsResource::replay);
  }

  @APIResponse(responseCode = "204", description = "Coluna removida")
  @DELETE
  @Path("/{columnId}")
  public Uni<Void> remove(@RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestPath @NotBlank String columnId,
      @RestHeader(HttpHeaders.IF_MATCH) @NotNull @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.run(workspaceId, idempotencyKey,
        command -> removeColumn.execute(new RemoveColumn.Command(
            new WorkspaceId(workspaceId), new BoardId(boardId),
            new ColumnId(columnId), Revisions.fromIfMatch(ifMatch), command)),
        receipt -> Uni.createFrom().voidItem());
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Coluna no lugar novo, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = ColumnResponse.class)))
  @POST
  @Path("/{columnId}/moves")
  public Uni<RestResponse<ColumnResponse>> move(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestPath @NotBlank String columnId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid ColumnMoveRequest request) {
    return policy(new Addressed(workspaceId, boardId, columnId, ifMatch),
        idempotencyKey, target -> repositionColumn.execute(
            new RepositionColumn.Command(target, request.index())));
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Limite de cartões definido, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = ColumnResponse.class)))
  @PUT
  @Path("/{columnId}/wip-limit")
  public Uni<RestResponse<ColumnResponse>> setWipLimit(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestPath @NotBlank String columnId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid WipLimitRequest request) {
    return policy(new Addressed(workspaceId, boardId, columnId, ifMatch),
        idempotencyKey, target -> setWipLimit
            .execute(new SetWipLimit.Command(target, request.toLimit())));
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Limite de cartões tirado, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = ColumnResponse.class)))
  @DELETE
  @Path("/{columnId}/wip-limit")
  public Uni<RestResponse<ColumnResponse>> removeWipLimit(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestPath @NotBlank String columnId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return policy(new Addressed(workspaceId, boardId, columnId, ifMatch),
        idempotencyKey, removeWipLimit::execute);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Coluna travada, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = ColumnResponse.class)))
  @POST
  @Path("/{columnId}/lock")
  public Uni<RestResponse<ColumnResponse>> lock(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestPath @NotBlank String columnId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return policy(new Addressed(workspaceId, boardId, columnId, ifMatch),
        idempotencyKey, lockColumn::execute);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Coluna destravada, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = ColumnResponse.class)))
  @POST
  @Path("/{columnId}/unlock")
  public Uni<RestResponse<ColumnResponse>> unlock(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestPath @NotBlank String columnId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return policy(new Addressed(workspaceId, boardId, columnId, ifMatch),
        idempotencyKey, unlockColumn::execute);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Coluna oculta, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = ColumnResponse.class)))
  @POST
  @Path("/{columnId}/hide")
  public Uni<RestResponse<ColumnResponse>> hide(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestPath @NotBlank String columnId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return policy(new Addressed(workspaceId, boardId, columnId, ifMatch),
        idempotencyKey, hideColumn::execute);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Coluna visível de novo, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = ColumnResponse.class)))
  @POST
  @Path("/{columnId}/show")
  public Uni<RestResponse<ColumnResponse>> show(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestPath @NotBlank String columnId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return policy(new Addressed(workspaceId, boardId, columnId, ifMatch),
        idempotencyKey, showColumn::execute);
  }

  /** A coluna que o comando de política endereça, com o If-Match opcional. */
  private record Addressed(String workspaceId, String boardId,
      String columnId, String ifMatch) {
  }

  private Uni<RestResponse<ColumnResponse>> policy(Addressed addressed,
      String idempotencyKey, Function<ColumnTarget, Uni<Column>> intention) {
    return commands.run(addressed.workspaceId(), idempotencyKey,
        command -> intention
            .apply(new ColumnTarget(new WorkspaceId(addressed.workspaceId()),
                new BoardId(addressed.boardId()),
                new ColumnId(addressed.columnId()),
                Revisions.fromOptionalIfMatch(addressed.ifMatch()), command))
            .map(column -> reply(Outcome.CHANGED, column)),
        ColumnsResource::replay);
  }

  private static Uni<RestResponse<ColumnResponse>> replay(Receipt receipt) {
    return Uni.createFrom()
        .item(reply(receipt.outcome(), receipt.result(Column.class)));
  }

  private static RestResponse<ColumnResponse> reply(Outcome outcome,
      Column column) {
    RestResponse.Status status = outcome == Outcome.CREATED
        ? RestResponse.Status.CREATED
        : RestResponse.Status.OK;
    return RestResponse.ResponseBuilder
        .create(status, ColumnResponse.of(column))
        .tag(Revisions.etag(column.revision())).build();
  }
}
