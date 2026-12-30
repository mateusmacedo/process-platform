package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.board.core.application.service.AddColumn;
import dev.processplatform.board.core.application.service.EditColumn;
import dev.processplatform.board.core.application.service.RemoveColumn;
import dev.processplatform.board.core.application.service.RepositionColumn;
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
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

/**
 * NOTE: as colunas saem na leitura do quadro, na ordem da tela; aqui ficam só
 * os comandos, todos com {@code boards:update} e {@code Idempotency-Key}
 * ({@link Commands}). O {@code PATCH} muda só o nome; lugar, limite, trava e
 * visibilidade têm as rotas de comando deles (ADR 0037), pelo
 * {@link ColumnCommands}, com o {@code If-Match} opcional: o lugar aqui, e os
 * outros em {@link ColumnWipLimitResource}, {@link ColumnLockResource} e
 * {@link ColumnVisibilityResource}.
 */
@APIResponse(responseCode = "400",
    description = "Entrada inválida ou Idempotency-Key ausente",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404", description = "Não encontrado",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "409",
    description = "A regra da coluna ou do quadro recusa o comando (na"
        + " remoção, a coluna citada pela versão em uso de um vínculo é"
        + " column_in_use), ou a chave de idempotência já foi usada em outro"
        + " pedido",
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
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class ColumnsResource {

  private final AddColumn addColumn;
  private final EditColumn editColumn;
  private final RemoveColumn removeColumn;
  private final RepositionColumn repositionColumn;
  private final Commands commands;
  private final ColumnCommands columnCommands;

  ColumnsResource(AddColumn addColumn, EditColumn editColumn,
      RemoveColumn removeColumn, RepositionColumn repositionColumn,
      Commands commands, ColumnCommands columnCommands) {
    this.addColumn = addColumn;
    this.editColumn = editColumn;
    this.removeColumn = removeColumn;
    this.repositionColumn = repositionColumn;
    this.commands = commands;
    this.columnCommands = columnCommands;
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
    return commands.run(workspaceId, AddColumn.REQUIRED, idempotencyKey,
        command -> addColumn
            .execute(new AddColumn.Command(new WorkspaceId(workspaceId),
                new BoardId(boardId), request.name(), command))
            .map(column -> ColumnCommands.reply(Outcome.CREATED, column)),
        ColumnCommands::replay);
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
    return commands.run(workspaceId, EditColumn.REQUIRED, idempotencyKey,
        command -> editColumn
            .execute(new EditColumn.Command(new WorkspaceId(workspaceId),
                new BoardId(boardId), new ColumnId(columnId),
                Revisions.fromIfMatch(ifMatch), request.newName(), command))
            .map(column -> ColumnCommands.reply(Outcome.CHANGED, column)),
        ColumnCommands::replay);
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
    return commands.run(workspaceId, RemoveColumn.REQUIRED, idempotencyKey,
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
    return columnCommands.run(
        new ColumnCommands.Addressed(workspaceId, boardId, columnId, ifMatch),
        RepositionColumn.REQUIRED,
        idempotencyKey, target -> repositionColumn.execute(
            new RepositionColumn.Command(target, request.index())));
  }
}
