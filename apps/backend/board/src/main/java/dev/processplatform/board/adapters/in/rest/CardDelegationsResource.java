package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.board.core.application.service.DelegateTask;
import dev.processplatform.board.core.domain.model.CardId;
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
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * A delegação de uma etapa do processo do cartão a um cartão filho (ADR
 * 0040): o board consulta a tarefa no {@code task} e cria o filho no fim da
 * coluna do dono, ligado a ela, numa transação. A tela do filho decide a
 * tarefa pela rota do {@code task}.
 */
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404",
    description = "Cartão não encontrado, ou tarefa que não é deste cartão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Tag(name = "Cards Resource")
@Path("/v1/workspaces/{workspaceId}/cards/{cardId}/delegations")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class CardDelegationsResource {

  private final DelegateTask delegateTask;
  private final Commands commands;
  private final CardReplies replies;

  CardDelegationsResource(DelegateTask delegateTask, Commands commands,
      CardReplies replies) {
    this.delegateTask = delegateTask;
    this.commands = commands;
    this.replies = replies;
  }

  @APIResponse(responseCode = "201", headers = @Header(ref = Revisions.ETAG),
      description = "O cartão filho, no fim da coluna do dono, com a tarefa"
          + " em delegatedTaskId e a revisão no ETag",
      content = @Content(schema = @Schema(implementation = CardResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Entrada inválida ou Idempotency-Key ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "A tarefa já foi decidida ou fechada (task_closed), outro"
          + " cartão filho já a executa (task_delegated), a execução está"
          + " pausada (run_paused), a coluna do dono está travada"
          + " (column_locked) ou cheia (column_wip_limit), o cartão está"
          + " arquivado, disputa com outro pedido ou chave de idempotência"
          + " reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "503",
      description = "O serviço de tarefas não respondeu (task_unavailable)"
          + " ou o access não deu as permissões (access_unavailable)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  public Uni<RestResponse<CardResponse>> delegate(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid DelegationRequest request) {
    return commands.run(workspaceId, DelegateTask.REQUIRED, idempotencyKey,
        command -> delegateTask
            .execute(new DelegateTask.Command(new WorkspaceId(workspaceId),
                new CardId(cardId), request.task(), command))
            .map(view -> CardReplies.reply(Outcome.CREATED, view)),
        receipt -> replies.replay(workspaceId, receipt));
  }
}
