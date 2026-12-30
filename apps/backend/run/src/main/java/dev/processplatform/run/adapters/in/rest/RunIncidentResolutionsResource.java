package dev.processplatform.run.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.rest.errors.ErrorResponse;
import dev.processplatform.run.core.application.service.RequestResolution;
import dev.processplatform.run.core.application.service.RunTarget;
import dev.processplatform.run.core.domain.model.IncidentId;
import dev.processplatform.run.core.domain.model.ResolutionReceipt;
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
 * A resolução de um incidente da execução (ADR 0043), com a permissão
 * {@code executions:manage} e a {@code Idempotency-Key}: a API confere na
 * execução que o incidente está aberto e aceita a resolução, grava a
 * resolução e o comando interno que a leva ao worker, na mesma transação, e
 * responde {@code 202} com o recibo; o motor aplica depois e, se recusar, o
 * incidente volta a ficar aberto.
 */
@Tag(name = "Runs Resource")
@Path("/v1/workspaces/{workspaceId}/runs/{runId}/incidents/{incidentId}"
    + "/resolutions")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class RunIncidentResolutionsResource {

  private final RequestResolution requestResolution;
  private final Commands commands;

  RunIncidentResolutionsResource(RequestResolution requestResolution,
      Commands commands) {
    this.requestResolution = requestResolution;
    this.commands = commands;
  }

  @APIResponse(responseCode = "202",
      description = "A resolução gravada, a caminho do motor",
      content = @Content(
          schema = @Schema(implementation = ResolutionReceiptResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Tipo, saída, valores, responsável, observação ou exceção"
          + " fora da regra, exceção sem campo barrado (invalid_input), mais de"
          + " 50 valores diferentes a conferir (too_many_checked_values) ou"
          + " Idempotency-Key ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403",
      description = "Sem permissão, inclusive a da exceção",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404",
      description = "Execução ou incidente não encontrado, ou execução com o"
          + " início pendente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "A execução está encerrada ou em cancelamento (run_closed)"
          + " ou pausada (run_paused), o incidente já foi resolvido"
          + " (incident_resolved), está sendo migrada"
          + " (migration_in_progress), a chave de idempotência foi usada em"
          + " outro pedido (idempotency_key_reused) ou outro pedido mudava a"
          + " execução ao mesmo tempo (conflict)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "422",
      description = "O incidente não aceita essa resolução"
          + " (resolution_not_allowed) ou a API de um campo o barrou"
          + " (field_check_refused, com os campos em fields)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "429",
      description = "Muitas conferências por API (too_many_checks)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "500", description = "Erro interno",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  public Uni<RestResponse<ResolutionReceiptResponse>> resolve(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String runId,
      @RestPath @NotBlank String incidentId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid ResolutionBody body) {
    WorkspaceId workspace = new WorkspaceId(workspaceId);
    RunId run = new RunId(runId);
    IncidentId incident = new IncidentId(incidentId);
    return commands.run(workspace, RequestResolution.REQUIRED, run,
        idempotencyKey,
        command -> Uni.createFrom()
            .deferred(() -> requestResolution
                .execute(new RequestResolution.Command(
                    new RunTarget(workspace, run), incident,
                    body.toRequest(), command)))
            .map(RunIncidentResolutionsResource::accepted),
        receipt -> Uni.createFrom().item(
            accepted(receipt.result().resolutionReceipt(incident))));
  }

  private static RestResponse<ResolutionReceiptResponse> accepted(
      ResolutionReceipt receipt) {
    return RestResponse.ResponseBuilder
        .create(RestResponse.Status.ACCEPTED,
            ResolutionReceiptResponse.of(receipt))
        .build();
  }
}
