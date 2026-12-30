package dev.processplatform.run.adapters.in.rest;

import java.util.function.Function;

import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.rest.errors.ErrorResponse;
import dev.processplatform.run.core.application.service.InterventionRequest;
import dev.processplatform.run.core.application.service.RequestCancellation;
import dev.processplatform.run.core.application.service.RequestPause;
import dev.processplatform.run.core.application.service.RequestResumption;
import dev.processplatform.run.core.application.service.RunTarget;
import dev.processplatform.run.core.domain.model.CommandRequest;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunPermission;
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
 * Os pedidos de cancelar, pausar e retomar a execução, com a permissão
 * {@code executions:manage} (ADR 0040): a API grava o pedido, com quem pediu e
 * o motivo, e o comando interno que leva o pedido ao worker, na mesma
 * transação; o motor cumpre depois. Responde {@code 202} com a execução como
 * ficou e o {@code Location} dela.
 */
@APIResponse(responseCode = "202",
    headers = @Header(name = RunInterventionsResource.LOCATION,
        description = "O caminho da execução",
        schema = @Schema(type = SchemaType.STRING)),
    description = "O pedido gravado, a caminho do motor",
    content = @Content(schema = @Schema(implementation = RunResponse.class)))
@APIResponse(responseCode = "400",
    description = "Motivo longo demais ou Idempotency-Key ausente",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404",
    description = "Execução não encontrada ou com o início pendente",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Tag(name = "Runs Resource")
@Path("/v1/workspaces/{workspaceId}/runs/{runId}")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class RunInterventionsResource {

  static final String LOCATION = "Location";

  private final RequestCancellation requestCancellation;
  private final RequestPause requestPause;
  private final RequestResumption requestResumption;
  private final Commands commands;

  RunInterventionsResource(RequestCancellation requestCancellation,
      RequestPause requestPause, RequestResumption requestResumption,
      Commands commands) {
    this.requestCancellation = requestCancellation;
    this.requestPause = requestPause;
    this.requestResumption = requestResumption;
    this.commands = commands;
  }

  @APIResponse(responseCode = "409",
      description = "A execução já foi encerrada (run_closed), está sendo"
          + " migrada (migration_in_progress), a chave de idempotência foi"
          + " usada em outro pedido (idempotency_key_reused) ou outro pedido"
          + " mudava a execução ao mesmo tempo (conflict)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Path("/cancellations")
  public Uni<RestResponse<RunResponse>> cancel(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String runId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid InterventionBody body) {
    return intervene(workspaceId, RequestCancellation.REQUIRED, runId,
        idempotencyKey, command -> requestCancellation
            .execute(request(workspaceId, runId, body, command)));
  }

  @APIResponse(responseCode = "409",
      description = "A execução está encerrada ou em cancelamento"
          + " (run_closed), já está pausada (run_paused), é uma execução"
          + " filha, que pausa com a mãe (run_is_child), está sendo migrada"
          + " (migration_in_progress), a chave de idempotência foi usada em"
          + " outro pedido (idempotency_key_reused) ou outro pedido mudava a"
          + " execução ao mesmo tempo (conflict)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Path("/pauses")
  public Uni<RestResponse<RunResponse>> pause(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String runId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid InterventionBody body) {
    return intervene(workspaceId, RequestPause.REQUIRED, runId,
        idempotencyKey, command -> requestPause
            .execute(request(workspaceId, runId, body, command)));
  }

  @APIResponse(responseCode = "409",
      description = "A execução está encerrada ou em cancelamento"
          + " (run_closed), não está pausada (run_not_paused), é uma execução"
          + " filha, que retoma com a mãe (run_is_child), está sendo migrada"
          + " (migration_in_progress), a chave de idempotência foi usada em"
          + " outro pedido (idempotency_key_reused) ou outro pedido mudava a"
          + " execução ao mesmo tempo (conflict)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Path("/resumptions")
  public Uni<RestResponse<RunResponse>> resume(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String runId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid InterventionBody body) {
    return intervene(workspaceId, RequestResumption.REQUIRED, runId,
        idempotencyKey, command -> requestResumption
            .execute(request(workspaceId, runId, body, command)));
  }

  private Uni<RestResponse<RunResponse>> intervene(String workspaceId,
      RunPermission required, String runId, String idempotencyKey,
      Function<CommandRequest, Uni<ProcessRun>> intervention) {
    WorkspaceId workspace = new WorkspaceId(workspaceId);
    return commands.run(workspace, required, new RunId(runId), idempotencyKey,
        command -> intervention.apply(command)
            .map(RunInterventionsResource::accepted),
        receipt -> Uni.createFrom().item(accepted(receipt.result())));
  }

  private static InterventionRequest request(String workspaceId, String runId,
      InterventionBody body, CommandRequest command) {
    return new InterventionRequest(
        new RunTarget(new WorkspaceId(workspaceId), new RunId(runId)),
        body.reasonGiven(), command);
  }

  private static RestResponse<RunResponse> accepted(ProcessRun run) {
    return RestResponse.ResponseBuilder
        .create(RestResponse.Status.ACCEPTED, RunResponse.of(run))
        .header(LOCATION, "/v1/workspaces/" + run.workspace().value()
            + "/runs/" + run.id().value())
        .build();
  }
}
