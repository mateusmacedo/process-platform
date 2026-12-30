package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.board.core.application.service.ActivateBinding;
import dev.processplatform.board.core.application.service.ListBindings;
import dev.processplatform.board.core.application.service.RemoveBinding;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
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
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

/**
 * Os vínculos entre coluna e processo do quadro (ADR 0040): a leitura dos
 * vínculos na versão em uso, a ativação de uma versão nova pela chave e a
 * remoção, que grava a versão seguinte inativa, as duas com o
 * {@code If-Match} opcional, que leva a versão em uso.
 */
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404", description = "Quadro não encontrado",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Tag(name = "Boards Resource")
@Path("/v1/workspaces/{workspaceId}/boards/{boardId}/bindings")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class BoardBindingsResource {

  private final ListBindings listBindings;
  private final ActivateBinding activateBinding;
  private final RemoveBinding removeBinding;
  private final Commands commands;

  BoardBindingsResource(ListBindings listBindings,
      ActivateBinding activateBinding, RemoveBinding removeBinding,
      Commands commands) {
    this.listBindings = listBindings;
    this.activateBinding = activateBinding;
    this.removeBinding = removeBinding;
    this.commands = commands;
  }

  @APIResponse(responseCode = "200",
      description = "Os vínculos do quadro, cada um na versão em uso, com as"
          + " ocorrências de evento que não viraram cartão, quando há alguma",
      content = @Content(
          schema = @Schema(implementation = BindingsResponse.class)))
  @GET
  public Uni<BindingsResponse> list(@RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId) {
    return listBindings
        .execute(new ListBindings.Command(new WorkspaceId(workspaceId),
            new BoardId(boardId)))
        .map(BindingsResponse::of);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "O vínculo na versão nova, ou na em uso quando nada"
          + " mudou, com a versão no ETag",
      content = @Content(
          schema = @Schema(implementation = BindingResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Entrada inválida, chave do vínculo malformada ou"
          + " Idempotency-Key ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Disputa com outra ativação ou chave de idempotência"
          + " reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O vínculo mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "422",
      description = "O vínculo não pode ser ativado (binding_invalid): a"
          + " versão do processo não está publicada, foi desativada ou não"
          + " tem o início que o gatilho pede; o processo ou o nome da mensagem"
          + " já inicia por outro vínculo; ou um marco ou uma coluna não"
          + " servem, cada motivo em fields",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "503",
      description = "O serviço de processos não respondeu"
          + " (process_unavailable); nada foi gravado"
          + " ou o access não deu as permissões (access_unavailable)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PUT
  @Path("/{bindingKey}")
  public Uni<RestResponse<BindingResponse>> activate(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestPath @NotBlank String bindingKey,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid BindingRequest request) {
    return commands.run(workspaceId, ActivateBinding.REQUIRED, idempotencyKey,
        command -> activateBinding
            .execute(new ActivateBinding.Command(new WorkspaceId(workspaceId),
                new BoardId(boardId), new BindingKey(bindingKey),
                request.toTerms(), Revisions.fromOptionalIfMatch(ifMatch),
                command))
            .map(BoardBindingsResource::reply),
        receipt -> Uni.createFrom()
            .item(reply(receipt.result(BoardBindingVersion.class))));
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "O vínculo na versão inativa que a remoção gravou (ou que"
          + " já estava gravada), com active falso, quem removeu e quando, e"
          + " a versão no ETag; o cartão em execução segue a versão fixada",
      content = @Content(
          schema = @Schema(implementation = BindingResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Chave do vínculo malformada ou Idempotency-Key ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404",
      description = "Quadro não encontrado ou sem o vínculo da chave",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Disputa com outra mudança do vínculo ou chave de"
          + " idempotência reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O vínculo mudou desde a leitura do If-Match (o removido"
          + " conta como 0)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @DELETE
  @Path("/{bindingKey}")
  public Uni<RestResponse<BindingResponse>> remove(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestPath @NotBlank String bindingKey,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.run(workspaceId, RemoveBinding.REQUIRED, idempotencyKey,
        command -> removeBinding
            .execute(new RemoveBinding.Command(new WorkspaceId(workspaceId),
                new BoardId(boardId), new BindingKey(bindingKey),
                Revisions.fromOptionalIfMatch(ifMatch), command))
            .map(BoardBindingsResource::reply),
        receipt -> Uni.createFrom()
            .item(reply(receipt.result(BoardBindingVersion.class))));
  }

  private static RestResponse<BindingResponse> reply(
      BoardBindingVersion binding) {
    return RestResponse.ResponseBuilder.ok(BindingResponse.of(binding))
        .tag(Revisions.toEtag(binding.revision())).build();
  }
}
