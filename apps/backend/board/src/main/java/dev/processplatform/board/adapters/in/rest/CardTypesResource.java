package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.board.core.application.service.AddCardType;
import dev.processplatform.board.core.application.service.DefineCardTypeFields;
import dev.processplatform.board.core.application.service.EditCardType;
import dev.processplatform.board.core.application.service.RemoveCardType;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardType;
import dev.processplatform.board.core.domain.model.CardTypeId;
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
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

/**
 * NOTE: os tipos de cartão saem na leitura do quadro; aqui ficam só os
 * comandos, todos com {@code boards:update} e {@code Idempotency-Key}
 * ({@link Commands}). O {@code PATCH} muda o nome e a cor, com
 * {@code If-Match}; os campos têm a rota de comando deles (ADR 0037), com o
 * {@code If-Match} opcional.
 */
@APIResponse(responseCode = "400",
    description = "Entrada inválida, esquema dos campos fora do recorte ou"
        + " Idempotency-Key ausente",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404", description = "Não encontrado",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "409",
    description = "Nome de outro tipo, tipo em uso, disputa com outro pedido"
        + " ou chave de idempotência já usada em outro pedido",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "412",
    description = "O tipo mudou desde a leitura do If-Match",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/boards/{boardId}/card-types")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class CardTypesResource {

  private final AddCardType addCardType;
  private final EditCardType editCardType;
  private final DefineCardTypeFields defineCardTypeFields;
  private final RemoveCardType removeCardType;
  private final Commands commands;

  CardTypesResource(AddCardType addCardType, EditCardType editCardType,
      DefineCardTypeFields defineCardTypeFields,
      RemoveCardType removeCardType, Commands commands) {
    this.addCardType = addCardType;
    this.editCardType = editCardType;
    this.defineCardTypeFields = defineCardTypeFields;
    this.removeCardType = removeCardType;
    this.commands = commands;
  }

  @APIResponse(responseCode = "201", headers = @Header(ref = Revisions.ETAG),
      description = "Tipo acrescentado ao catálogo, com a revisão no ETag",
      content = @Content(
          schema = @Schema(implementation = CardTypeResponse.class)))
  @POST
  public Uni<RestResponse<CardTypeResponse>> add(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid CardTypeRequest request) {
    return commands.run(workspaceId, AddCardType.REQUIRED, idempotencyKey,
        command -> addCardType
            .execute(new AddCardType.Command(new WorkspaceId(workspaceId),
                new BoardId(boardId), request.name(), request.toColor(),
                request.toFields(), command))
            .map(type -> reply(Outcome.CREATED, type)),
        CardTypesResource::replay);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Tipo alterado, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = CardTypeResponse.class)))
  @PATCH
  @Path("/{typeId}")
  public Uni<RestResponse<CardTypeResponse>> edit(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId, @RestPath @NotBlank String typeId,
      @RestHeader(HttpHeaders.IF_MATCH) @NotNull @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid CardTypeChangesRequest request) {
    return commands.run(workspaceId, EditCardType.REQUIRED, idempotencyKey,
        command -> editCardType
            .execute(new EditCardType.Command(new WorkspaceId(workspaceId),
                new BoardId(boardId), new CardTypeId(typeId),
                Revisions.fromIfMatch(ifMatch), request.newName(),
                request.newColor(), command))
            .map(type -> reply(Outcome.CHANGED, type)),
        CardTypesResource::replay);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Campos do tipo definidos, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = CardTypeResponse.class)))
  @PUT
  @Path("/{typeId}/fields")
  public Uni<RestResponse<CardTypeResponse>> defineFields(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId, @RestPath @NotBlank String typeId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @RequestBody(description = "O recorte de JSON Schema 2020-12 dos"
          + " campos: properties e required, com campos de texto, número,"
          + " data, sim ou não e lista de opções",
          content = @Content(schema = @Schema(
              type = SchemaType.OBJECT))) @NotNull JsonNode schema) {
    return commands.run(workspaceId, DefineCardTypeFields.REQUIRED,
        idempotencyKey,
        command -> defineCardTypeFields
            .execute(new DefineCardTypeFields.Command(
                new WorkspaceId(workspaceId), new BoardId(boardId),
                new CardTypeId(typeId),
                Revisions.fromOptionalIfMatch(ifMatch),
                FieldsBody.schemaOf(schema), command))
            .map(type -> reply(Outcome.CHANGED, type)),
        CardTypesResource::replay);
  }

  @APIResponse(responseCode = "204", description = "Tipo removido")
  @DELETE
  @Path("/{typeId}")
  public Uni<Void> remove(@RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId, @RestPath @NotBlank String typeId,
      @RestHeader(HttpHeaders.IF_MATCH) @NotNull @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.run(workspaceId, RemoveCardType.REQUIRED, idempotencyKey,
        command -> removeCardType.execute(new RemoveCardType.Command(
            new WorkspaceId(workspaceId), new BoardId(boardId),
            new CardTypeId(typeId), Revisions.fromIfMatch(ifMatch), command)),
        receipt -> Uni.createFrom().voidItem());
  }

  private static Uni<RestResponse<CardTypeResponse>> replay(
      Receipt receipt) {
    return Uni.createFrom()
        .item(reply(receipt.outcome(), receipt.result(CardType.class)));
  }

  private static RestResponse<CardTypeResponse> reply(Outcome outcome,
      CardType type) {
    RestResponse.Status status = outcome == Outcome.CREATED
        ? RestResponse.Status.CREATED
        : RestResponse.Status.OK;
    return RestResponse.ResponseBuilder
        .create(status, CardTypeResponse.of(type))
        .tag(Revisions.toEtag(type.revision())).build();
  }
}
