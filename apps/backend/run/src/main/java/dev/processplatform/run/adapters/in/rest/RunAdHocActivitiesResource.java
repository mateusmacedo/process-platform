package dev.processplatform.run.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.rest.errors.ErrorResponse;
import dev.processplatform.run.core.application.service.RequestAdHocActivity;
import dev.processplatform.run.core.application.service.RunTarget;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.AdHocCommand;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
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
 * As tarefas avulsas de uma execução, que não estão no desenho do processo
 * (ADR 0043), com a permissão {@code executions:manage}: quem conduz a
 * execução abre uma e cancela a que está aberta. A API confere que a execução
 * está ativa, grava o pedido e a mensagem que o leva ao worker, na mesma
 * transação, e responde {@code 202}; o motor o aplica depois.
 */
@Tag(name = "Runs Resource")
@Path("/v1/workspaces/{workspaceId}/runs/{runId}/ad-hoc-activities")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class RunAdHocActivitiesResource {

  private final RequestAdHocActivity requestAdHocActivity;
  private final Commands commands;

  RunAdHocActivitiesResource(RequestAdHocActivity requestAdHocActivity,
      Commands commands) {
    this.requestAdHocActivity = requestAdHocActivity;
    this.commands = commands;
  }

  @APIResponse(responseCode = "202",
      description = "O pedido gravado, a caminho do motor",
      content = @Content(
          schema = @Schema(implementation = AdHocReceiptResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Nome ausente ou longo demais, prazo inválido ou no"
          + " passado, candidato repetido, ou Idempotency-Key ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404",
      description = "Execução não encontrada ou com o início pendente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "A execução está encerrada ou em cancelamento"
          + " (run_closed), está pausada (run_paused), está sendo migrada"
          + " (migration_in_progress), a chave de idempotência foi usada em"
          + " outro pedido (idempotency_key_reused) ou outro pedido mudava a"
          + " execução ao mesmo tempo (conflict)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "500", description = "Erro interno",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Consumes(MediaType.APPLICATION_JSON)
  public Uni<RestResponse<AdHocReceiptResponse>> open(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String runId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid AdHocActivityBody body) {
    return request(new RunTarget(new WorkspaceId(workspaceId),
        new RunId(runId)),
        body.toCommand(new IdempotencyKey(idempotencyKey)));
  }

  @APIResponse(responseCode = "202",
      description = "O cancelamento gravado, a caminho do motor",
      content = @Content(
          schema = @Schema(implementation = AdHocReceiptResponse.class)))
  @APIResponse(responseCode = "400", description = "Idempotency-Key ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404",
      description = "Execução não encontrada ou com o início pendente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "A execução está encerrada ou em cancelamento"
          + " (run_closed), está pausada (run_paused), a tarefa avulsa já não"
          + " está aberta (activation_not_waiting), a execução está sendo"
          + " migrada (migration_in_progress), a chave de idempotência foi"
          + " usada em outro pedido (idempotency_key_reused) ou outro pedido"
          + " mudava a execução ao mesmo tempo (conflict)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "500", description = "Erro interno",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Path("/{activationId}/cancellations")
  public Uni<RestResponse<AdHocReceiptResponse>> cancel(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String runId,
      @RestPath @NotBlank String activationId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return request(new RunTarget(new WorkspaceId(workspaceId),
        new RunId(runId)),
        new AdHocCommand.Cancel(new IdempotencyKey(idempotencyKey),
            new ActivationId(activationId)));
  }

  private Uni<RestResponse<AdHocReceiptResponse>> request(RunTarget target,
      AdHocCommand asked) {
    return commands.run(target.workspace(), RequestAdHocActivity.REQUIRED,
        target.run(), asked.requestId().value(),
        command -> requestAdHocActivity
            .execute(new RequestAdHocActivity.Command(target, asked, command))
            .map(RunAdHocActivitiesResource::accepted),
        receipt -> Uni.createFrom().item(accepted(asked.requestId())));
  }

  private static RestResponse<AdHocReceiptResponse> accepted(
      IdempotencyKey requestId) {
    return RestResponse.ResponseBuilder
        .create(RestResponse.Status.ACCEPTED,
            AdHocReceiptResponse.of(requestId))
        .build();
  }
}
