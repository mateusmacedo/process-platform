package dev.processplatform.run.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.rest.errors.ErrorResponse;
import dev.processplatform.run.core.application.service.RequestMessage;
import dev.processplatform.run.core.application.service.RunTarget;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.MessageReceipt;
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
 * A mensagem do processo que uma pessoa registra para a espera de uma ativação
 * (ADR 0057), com a permissão {@code executions:manage}: a
 * {@code Idempotency-Key} é o identificador da mensagem. A API confere na
 * execução que a ativação espera aquela mensagem, na etapa ou numa borda, grava
 * o fato que a leva ao worker e responde {@code 202} com o recibo; o motor a
 * entrega depois.
 */
@Tag(name = "Runs Resource")
@Path("/v1/workspaces/{workspaceId}/runs/{runId}/messages")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class RunMessagesResource {

  private final RequestMessage requestMessage;
  private final Commands commands;

  RunMessagesResource(RequestMessage requestMessage, Commands commands) {
    this.requestMessage = requestMessage;
    this.commands = commands;
  }

  @APIResponse(responseCode = "202",
      description = "A mensagem gravada, a caminho do motor",
      content = @Content(
          schema = @Schema(implementation = MessageReceiptResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Ativação ou mensagem ausente ou longa demais, valor fora"
          + " das formas aceitas ou Idempotency-Key ausente",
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
          + " (run_closed), a ativação não espera essa mensagem"
          + " (activation_not_waiting), está sendo migrada"
          + " (migration_in_progress), a chave de idempotência foi usada em"
          + " outro pedido (idempotency_key_reused) ou outro pedido mudava a"
          + " execução ao mesmo tempo (conflict)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "500", description = "Erro interno",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  public Uni<RestResponse<MessageReceiptResponse>> message(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String runId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid MessageBody body) {
    WorkspaceId workspace = new WorkspaceId(workspaceId);
    RunId run = new RunId(runId);
    ActivationId activation = new ActivationId(body.activationId());
    return commands.run(workspace, RequestMessage.REQUIRED, run,
        idempotencyKey,
        command -> requestMessage
            .execute(new RequestMessage.Command(new RunTarget(workspace, run),
                activation, body.messageName(),
                FieldValues.payload(body.values()), command))
            .map(RunMessagesResource::accepted),
        receipt -> Uni.createFrom().item(accepted(receipt.result()
            .messageReceipt(activation, body.messageName()))));
  }

  private static RestResponse<MessageReceiptResponse> accepted(
      MessageReceipt receipt) {
    return RestResponse.ResponseBuilder
        .create(RestResponse.Status.ACCEPTED,
            MessageReceiptResponse.of(receipt))
        .build();
  }
}
