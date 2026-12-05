package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.application.service.AddColumn;
import dev.playground.board.core.application.service.ConfigureColumn;
import dev.playground.board.core.application.service.RemoveColumn;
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
 * NOTE: as colunas saem na leitura do quadro, na ordem da tela; aqui ficam só
 * os comandos, todos com {@code boards:update}.
 */
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404",
    description = "Quadro ou coluna não encontrados",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/boards/{boardId}/columns")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class ColumnsResource {

  private final AddColumn addColumn;
  private final ConfigureColumn configureColumn;
  private final RemoveColumn removeColumn;

  ColumnsResource(AddColumn addColumn, ConfigureColumn configureColumn,
      RemoveColumn removeColumn) {
    this.addColumn = addColumn;
    this.configureColumn = configureColumn;
    this.removeColumn = removeColumn;
  }

  @APIResponse(responseCode = "201",
      description = "Coluna criada no fim do quadro, com a revisão no ETag",
      content = @Content(
          schema = @Schema(implementation = ColumnResponse.class)))
  @APIResponse(responseCode = "400", description = "Entrada inválida",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  public Uni<RestResponse<ColumnResponse>> add(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @NotNull @Valid ColumnRequest request) {
    return addColumn
        .execute(new AddColumn.Command(new WorkspaceId(workspaceId),
            new BoardId(boardId), request.name()))
        .map(column -> withRevision(RestResponse.ResponseBuilder
            .create(RestResponse.Status.CREATED, ColumnResponse.of(column)),
            column));
  }

  @APIResponse(responseCode = "200",
      description = "Coluna alterada, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = ColumnResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Entrada inválida ou If-Match ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Limite abaixo da ocupação (column_wip_below_occupancy),"
          + " limite na coluna de conclusão ou a última coluna visível"
          + " (conflict)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "A coluna mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PATCH
  @Path("/{columnId}")
  public Uni<RestResponse<ColumnResponse>> configure(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestPath @NotBlank String columnId,
      @RestHeader(HttpHeaders.IF_MATCH) @NotNull @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @NotNull @Valid ColumnChangesRequest request) {
    return configureColumn.execute(new ConfigureColumn.Command(
        new WorkspaceId(workspaceId), new BoardId(boardId),
        new ColumnId(columnId), Revisions.fromIfMatch(ifMatch),
        request.newName(), request.newIndex(), request.newWip(),
        request.newHidden(), request.newLocked()))
        .map(column -> withRevision(
            RestResponse.ResponseBuilder.ok(ColumnResponse.of(column)),
            column));
  }

  @APIResponse(responseCode = "204", description = "Coluna removida")
  @APIResponse(responseCode = "400", description = "If-Match ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "A coluna tem cartões (column_has_cards), é a coluna de"
          + " conclusão ou a última do quadro (conflict)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "A coluna mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @DELETE
  @Path("/{columnId}")
  public Uni<Void> remove(@RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestPath @NotBlank String columnId,
      @RestHeader(HttpHeaders.IF_MATCH) @NotNull @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch) {
    return removeColumn.execute(new RemoveColumn.Command(
        new WorkspaceId(workspaceId), new BoardId(boardId),
        new ColumnId(columnId), Revisions.fromIfMatch(ifMatch)));
  }

  private static RestResponse<ColumnResponse> withRevision(
      RestResponse.ResponseBuilder<ColumnResponse> response, Column column) {
    return response.tag(Revisions.etag(column.revision())).build();
  }
}
