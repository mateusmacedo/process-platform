package dev.processplatform.run.adapters.in.rest;

import java.util.Optional;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;

import dev.processplatform.rest.errors.ErrorResponse;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.application.service.ListChildRuns;
import dev.processplatform.run.core.application.service.ListRunTimeline;
import dev.processplatform.run.core.application.service.ListRuns;
import dev.processplatform.run.core.application.service.RunTarget;
import dev.processplatform.run.core.application.service.ViewRun;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.constraints.NotBlank;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * As leituras da projeção das execuções (ADR 0040), com a permissão
 * {@code executions:read}: a lista do workspace, a execução, a linha do
 * tempo e as execuções filhas dela (ADR 0043). A execução de início ainda
 * pendente (a reserva do
 * {@code board} sem a projeção) responde {@code 404}.
 */
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Tag(name = "Runs Resource")
@Path("/v1/workspaces/{workspaceId}/runs")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class RunsResource {

  private static final String UNKNOWN_STATE = "Ciclo de vida desconhecido."
      + " Use active, paused, cancelling ou closed.";

  private final ListRuns listRuns;
  private final ViewRun viewRun;
  private final ListRunTimeline listRunTimeline;
  private final ListChildRuns listChildRuns;

  RunsResource(ListRuns listRuns, ViewRun viewRun,
      ListRunTimeline listRunTimeline, ListChildRuns listChildRuns) {
    this.listRuns = listRuns;
    this.viewRun = viewRun;
    this.listRunTimeline = listRunTimeline;
    this.listChildRuns = listChildRuns;
  }

  @APIResponse(responseCode = "200",
      description = "Uma página das execuções, pelo ciclo de vida e, dentro"
          + " dele, da iniciada há mais tempo para a mais nova",
      content = @Content(schema = @Schema(implementation = RunsResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Ciclo de vida desconhecido ou cursor de outra lista",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  public Uni<RunsResponse> list(@RestPath @NotBlank String workspaceId,
      @Parameter(description = "O ciclo de vida das execuções; sem ele,"
          + " todos",
          schema = @Schema(enumeration = {"active", "paused", "cancelling",
              "closed"})) @RestQuery String state,
      @Parameter(
          description = "O nextCursor da página anterior") @RestQuery String cursor) {
    return Uni.createFrom()
        .deferred(() -> listRuns.execute(new ListRuns.Command(
            new WorkspaceId(workspaceId), stateOf(state), Optional.empty(),
            Queries.given(cursor).orElse(null))))
        .map(RunsResponse::of);
  }

  @APIResponse(responseCode = "200",
      description = "A execução: ciclo de vida, etapas em curso, pedido"
          + " pendente, encerramento e versão",
      content = @Content(schema = @Schema(implementation = RunResponse.class)))
  @APIResponse(responseCode = "404",
      description = "Execução não encontrada ou com o início pendente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  @Path("/{runId}")
  public Uni<RunResponse> view(@RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String runId) {
    return viewRun
        .execute(new RunTarget(new WorkspaceId(workspaceId), new RunId(runId)))
        .map(RunResponse::of);
  }

  @APIResponse(responseCode = "200",
      description = "Uma página da linha do tempo, do registro mais recente"
          + " ao mais antigo",
      content = @Content(
          schema = @Schema(implementation = RunTimelineResponse.class)))
  @APIResponse(responseCode = "400", description = "Cursor inválido",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404",
      description = "Execução não encontrada ou com o início pendente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  @Path("/{runId}/timeline")
  public Uni<RunTimelineResponse> timeline(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String runId,
      @Parameter(
          description = "O nextCursor da página anterior") @RestQuery String cursor) {
    return listRunTimeline
        .execute(new ListRunTimeline.Command(
            new RunTarget(new WorkspaceId(workspaceId), new RunId(runId)),
            Queries.given(cursor).orElse(null)))
        .map(RunTimelineResponse::of);
  }

  @APIResponse(responseCode = "200",
      description = "Uma página das execuções filhas, da iniciada há mais"
          + " tempo para a mais nova",
      content = @Content(schema = @Schema(implementation = RunsResponse.class)))
  @APIResponse(responseCode = "400", description = "Cursor inválido",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404",
      description = "Execução não encontrada ou com o início pendente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  @Path("/{runId}/children")
  public Uni<RunsResponse> children(@RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String runId,
      @Parameter(
          description = "O nextCursor da página anterior") @RestQuery String cursor) {
    return listChildRuns
        .execute(new ListChildRuns.Command(
            new RunTarget(new WorkspaceId(workspaceId), new RunId(runId)),
            Queries.given(cursor).orElse(null)))
        .map(RunsResponse::of);
  }

  private static Optional<Lifecycle> stateOf(String state) {
    return Queries.given(state).map(RunsResource::lifecycleNamed);
  }

  private static Lifecycle lifecycleNamed(String name) {
    for (Lifecycle lifecycle : Lifecycle.values()) {
      if (lifecycle.value().equals(name)) {
        return lifecycle;
      }
    }
    throw RunError.invalidInput(UNKNOWN_STATE);
  }
}
