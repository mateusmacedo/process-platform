package dev.processplatform.run.adapters.in.rest;

import dev.processplatform.rest.errors.ErrorResponse;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.run.adapters.in.rest.MigrationBodies.AnalysisResponse;
import dev.processplatform.run.core.application.service.GetMigrationAnalysis;
import dev.processplatform.run.core.application.service.RequestMigrationAnalysis;
import dev.processplatform.run.core.domain.model.CommandRequest;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.MigrationAnalysis;
import dev.processplatform.run.core.domain.model.MigrationAnalysisId;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * A análise do plano: o pedido grava o cabeçalho em {@code RUNNING} e o comando
 * para o worker, e responde {@code 202} com o {@code Location}; a leitura traz
 * o relatório por execução com os motivos. A mesma {@code Idempotency-Key} no
 * mesmo plano devolve a análise que a primeira gravou.
 */
@Path("/v1/workspaces/{workspaceId}/migration-plans/{planId}/analyses")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class MigrationAnalysesResource {

  private final RequestMigrationAnalysis request;
  private final GetMigrationAnalysis get;
  private final IncomingRequest incoming;

  MigrationAnalysesResource(RequestMigrationAnalysis request,
      GetMigrationAnalysis get, IncomingRequest incoming) {
    this.request = request;
    this.get = get;
    this.incoming = incoming;
  }

  @POST
  @APIResponse(responseCode = "202",
      description = "A análise pedida",
      content = @Content(
          schema = @Schema(implementation = AnalysisResponse.class)))
  public Uni<RestResponse<AnalysisResponse>> request(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String planId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return request.execute(new WorkspaceId(workspaceId),
        new MigrationPlanId(planId), command(idempotencyKey))
        .map(analysis -> answer(workspaceId, planId, analysis,
            RestResponse.Status.ACCEPTED));
  }

  @GET
  @Path("/{analysisId}")
  @APIResponse(responseCode = "200",
      description = "A análise",
      content = @Content(
          schema = @Schema(implementation = AnalysisResponse.class)))
  public Uni<RestResponse<AnalysisResponse>> read(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String planId,
      @RestPath @NotBlank String analysisId) {
    return get.execute(new WorkspaceId(workspaceId),
        new MigrationPlanId(planId), new MigrationAnalysisId(analysisId))
        .map(analysis -> answer(workspaceId, planId, analysis,
            RestResponse.Status.OK));
  }

  private CommandRequest command(String key) {
    return new CommandRequest(new IdempotencyKey(key), incoming.hash(),
        incoming.requestId());
  }

  private static RestResponse<AnalysisResponse> answer(String workspaceId,
      String planId, MigrationAnalysis analysis, RestResponse.Status status) {
    return RestResponse.ResponseBuilder
        .create(status, AnalysisResponse.of(analysis))
        .header(MigrationPlansResource.LOCATION, "/v1/workspaces/" + workspaceId
            + "/migration-plans/" + planId + "/analyses/"
            + analysis.id().value())
        .build();
  }
}
