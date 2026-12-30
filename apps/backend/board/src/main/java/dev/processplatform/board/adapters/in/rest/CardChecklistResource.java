package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.board.core.application.service.AddChecklistItem;
import dev.processplatform.board.core.application.service.CheckChecklistItem;
import dev.processplatform.board.core.application.service.ConvertChecklistItem;
import dev.processplatform.board.core.application.service.RemoveChecklistItem;
import dev.processplatform.board.core.application.service.UncheckChecklistItem;
import dev.processplatform.board.core.domain.model.ChecklistItemId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

/**
 * O checklist do cartão, comandos de política (ADR 0037): o {@code If-Match}
 * é opcional, e cada comando responde o cartão com o checklist inteiro, menos
 * a conversão do item em cartão filho, que responde o filho criado.
 */
@APIResponse(responseCode = "400",
    description = "Entrada inválida ou Idempotency-Key ausente",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404",
    description = "Cartão ou item do checklist não encontrado",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "409",
    description = "Checklist cheio, disputa com outro pedido ou chave de"
        + " idempotência reaproveitada",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "412",
    description = "O cartão mudou desde a leitura do If-Match",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/cards/{cardId}/checklist")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class CardChecklistResource {

  private final AddChecklistItem addChecklistItem;
  private final CheckChecklistItem checkChecklistItem;
  private final UncheckChecklistItem uncheckChecklistItem;
  private final RemoveChecklistItem removeChecklistItem;
  private final ConvertChecklistItem convertChecklistItem;
  private final CardCommands commands;

  CardChecklistResource(AddChecklistItem addChecklistItem,
      CheckChecklistItem checkChecklistItem,
      UncheckChecklistItem uncheckChecklistItem,
      RemoveChecklistItem removeChecklistItem,
      ConvertChecklistItem convertChecklistItem, CardCommands commands) {
    this.addChecklistItem = addChecklistItem;
    this.checkChecklistItem = checkChecklistItem;
    this.uncheckChecklistItem = uncheckChecklistItem;
    this.removeChecklistItem = removeChecklistItem;
    this.convertChecklistItem = convertChecklistItem;
    this.commands = commands;
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Item no fim do checklist, com a revisão nova do cartão"
          + " no ETag",
      content = @Content(schema = @Schema(implementation = CardResponse.class)))
  @POST
  public Uni<RestResponse<CardResponse>> add(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid ChecklistItemRequest request) {
    return commands.run(
        new CardCommands.Addressed(workspaceId, cardId, ifMatch,
            idempotencyKey),
        AddChecklistItem.REQUIRED,
        target -> addChecklistItem
            .execute(new AddChecklistItem.Command(target, request.text())));
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Item feito, com a revisão nova do cartão no ETag",
      content = @Content(schema = @Schema(implementation = CardResponse.class)))
  @POST
  @Path("/{itemId}/check")
  public Uni<RestResponse<CardResponse>> check(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId, @RestPath @NotBlank String itemId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.run(
        new CardCommands.Addressed(workspaceId, cardId, ifMatch,
            idempotencyKey),
        CheckChecklistItem.REQUIRED,
        target -> checkChecklistItem.execute(new CheckChecklistItem.Command(
            target, new ChecklistItemId(itemId))));
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Item desmarcado, com a revisão nova do cartão no ETag",
      content = @Content(schema = @Schema(implementation = CardResponse.class)))
  @POST
  @Path("/{itemId}/uncheck")
  public Uni<RestResponse<CardResponse>> uncheck(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId, @RestPath @NotBlank String itemId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.run(
        new CardCommands.Addressed(workspaceId, cardId, ifMatch,
            idempotencyKey),
        UncheckChecklistItem.REQUIRED,
        target -> uncheckChecklistItem.execute(
            new UncheckChecklistItem.Command(target,
                new ChecklistItemId(itemId))));
  }

  @APIResponse(responseCode = "201", headers = @Header(ref = Revisions.ETAG),
      description = "Cartão filho criado no fim da coluna do pai, com o texto"
          + " do item como título e a revisão dele no ETag; o item saiu do"
          + " checklist do pai",
      content = @Content(schema = @Schema(implementation = CardResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Coluna do pai travada (column_locked), coluna cheia sob"
          + " limite rígido (column_wip_limit), disputa com outro pedido ou"
          + " chave de idempotência reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Path("/{itemId}/convert")
  public Uni<RestResponse<CardResponse>> convert(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId, @RestPath @NotBlank String itemId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.create(
        new CardCommands.Addressed(workspaceId, cardId, ifMatch,
            idempotencyKey),
        ConvertChecklistItem.REQUIRED,
        target -> convertChecklistItem.execute(
            new ConvertChecklistItem.Command(target,
                new ChecklistItemId(itemId))));
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Item fora do checklist, com a revisão nova do cartão no"
          + " ETag",
      content = @Content(schema = @Schema(implementation = CardResponse.class)))
  @DELETE
  @Path("/{itemId}")
  public Uni<RestResponse<CardResponse>> remove(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId, @RestPath @NotBlank String itemId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.run(
        new CardCommands.Addressed(workspaceId, cardId, ifMatch,
            idempotencyKey),
        RemoveChecklistItem.REQUIRED,
        target -> removeChecklistItem.execute(
            new RemoveChecklistItem.Command(target,
                new ChecklistItemId(itemId))));
  }
}
