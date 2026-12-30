package dev.processplatform.run.adapters.in.rest;

import dev.processplatform.rest.errors.ErrorResponse;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import java.util.Optional;
import java.util.UUID;

import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.run.adapters.in.rest.MigrationBodies.PlanBody;
import dev.processplatform.run.adapters.in.rest.MigrationBodies.PlanPatchBody;
import dev.processplatform.run.adapters.in.rest.MigrationBodies.PlanResponse;
import dev.processplatform.run.core.application.service.CreateMigrationPlan;
import dev.processplatform.run.core.application.service.GetMigrationPlan;
import dev.processplatform.run.core.application.service.UpdateMigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * O plano de migração entre duas versões do mesmo processo, com a permissão
 * {@code executions:migrate}. A troca do mapa exige a revisão lida no
 * {@code If-Match}: sem ele, 428; com revisão velha, 412.
 */
@Path("/v1/workspaces/{workspaceId}/migration-plans")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class MigrationPlansResource {

  static final String LOCATION = "Location";

  private final CreateMigrationPlan create;
  private final GetMigrationPlan get;
  private final UpdateMigrationPlan update;

  MigrationPlansResource(CreateMigrationPlan create, GetMigrationPlan get,
      UpdateMigrationPlan update) {
    this.create = create;
    this.get = get;
    this.update = update;
  }

  @POST
  @APIResponse(responseCode = "201",
      description = "O plano criado",
      content = @Content(
          schema = @Schema(implementation = PlanResponse.class)))
  public Uni<RestResponse<PlanResponse>> create(
      @RestPath @NotBlank String workspaceId,
      @NotNull @Valid PlanBody body) {
    MigrationPlanId id = new MigrationPlanId(UUID.randomUUID().toString());
    return create.execute(new WorkspaceId(workspaceId), id,
        new ProcessRef(body.processId(), body.fromVersion()),
        new ProcessRef(body.processId(), body.toVersion()),
        Optional.ofNullable(body.nodeMap()))
        .map(plan -> answer(workspaceId, plan, RestResponse.Status.CREATED));
  }

  @GET
  @Path("/{planId}")
  @APIResponse(responseCode = "200",
      description = "O plano",
      content = @Content(
          schema = @Schema(implementation = PlanResponse.class)))
  public Uni<RestResponse<PlanResponse>> read(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String planId) {
    return get.execute(new WorkspaceId(workspaceId),
        new MigrationPlanId(planId))
        .map(plan -> answer(workspaceId, plan, RestResponse.Status.OK));
  }

  @PATCH
  @Path("/{planId}")
  @APIResponse(responseCode = "200",
      description = "O plano com o mapa novo",
      content = @Content(
          schema = @Schema(implementation = PlanResponse.class)))
  public Uni<RestResponse<PlanResponse>> replaceMap(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String planId,
      @RestHeader(MigrationIfMatch.IF_MATCH) String ifMatch,
      @NotNull @Valid PlanPatchBody body) {
    return update.execute(new WorkspaceId(workspaceId),
        new MigrationPlanId(planId), MigrationIfMatch.revision(ifMatch),
        body.nodeMap())
        .map(plan -> answer(workspaceId, plan, RestResponse.Status.OK));
  }

  private static RestResponse<PlanResponse> answer(String workspaceId,
      MigrationPlan plan, RestResponse.Status status) {
    return RestResponse.ResponseBuilder
        .create(status, PlanResponse.of(plan))
        .header(LOCATION, "/v1/workspaces/" + workspaceId
            + "/migration-plans/" + plan.id().value())
        .header(MigrationIfMatch.ETAG,
            MigrationIfMatch.entityTag(plan.revision().value()))
        .build();
  }
}
