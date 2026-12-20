package dev.playground.run.adapters.in.rest;

import static dev.playground.run.adapters.in.rest.MigrationBodies.BatchBody;
import static dev.playground.run.adapters.in.rest.MigrationBodies.BatchResponse;
import static dev.playground.run.adapters.in.rest.MigrationBodies.ItemResponse;
import static dev.playground.run.adapters.in.rest.MigrationBodies.ReportResponse;

import dev.playground.run.core.application.service.CancelMigrationBatch;
import dev.playground.run.core.application.service.GetMigrationBatch;
import dev.playground.run.core.application.service.MigrationBatchView;
import dev.playground.run.core.application.service.StartMigrationBatch;
import dev.playground.run.core.domain.model.CommandRequest;
import dev.playground.run.core.domain.model.IdempotencyKey;
import dev.playground.run.core.domain.model.MigrationAnalysisId;
import dev.playground.run.core.domain.model.MigrationBatch;
import dev.playground.run.core.domain.model.MigrationBatchId;
import dev.playground.run.core.domain.model.MigrationPlanId;
import dev.playground.run.core.domain.model.RunId;
import dev.playground.run.core.domain.model.WorkspaceId;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.List;
import java.util.Optional;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

/**
 * Os lotes de migração: o início (com a {@code Idempotency-Key}, {@code 202} e
 * o {@code Location}), a leitura com o estado de cada item e o cancelamento dos
 * itens que ainda não começaram.
 */
@Path("/v1/workspaces/{workspaceId}")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
public class MigrationBatchesResource {

  private final StartMigrationBatch start;
  private final GetMigrationBatch get;
  private final CancelMigrationBatch cancel;
  private final IncomingRequest incoming;

  MigrationBatchesResource(StartMigrationBatch start, GetMigrationBatch get,
      CancelMigrationBatch cancel, IncomingRequest incoming) {
    this.start = start;
    this.get = get;
    this.cancel = cancel;
    this.incoming = incoming;
  }

  @POST
  @Path("/migration-plans/{planId}/batches")
  @Consumes(MediaType.APPLICATION_JSON)
  public Uni<RestResponse<BatchResponse>> start(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String planId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid BatchBody body) {
    List<RunId> runs = body.runIds().stream().map(RunId::new).toList();
    StartMigrationBatch.Request request = new StartMigrationBatch.Request(
        new MigrationAnalysisId(body.analysisId()), runs,
        Optional.ofNullable(body.maxItems()),
        Optional.ofNullable(body.maxInFlight()));
    return start.execute(new WorkspaceId(workspaceId),
        new MigrationPlanId(planId), request, command(idempotencyKey))
        .map(batch -> accepted(workspaceId, batch));
  }

  @GET
  @Path("/migration-batches/{batchId}")
  public Uni<RestResponse<BatchResponse>> read(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String batchId) {
    return get.execute(new WorkspaceId(workspaceId),
        new MigrationBatchId(batchId))
        .map(view -> RestResponse.ResponseBuilder
            .create(RestResponse.Status.OK, BatchResponse.of(view)).build());
  }

  @POST
  @Path("/migration-batches/{batchId}/cancellations")
  public Uni<RestResponse<BatchResponse>> cancel(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String batchId) {
    return cancel.execute(new WorkspaceId(workspaceId),
        new MigrationBatchId(batchId))
        .map(view -> RestResponse.ResponseBuilder
            .create(RestResponse.Status.OK, BatchResponse.of(view)).build());
  }

  private CommandRequest command(String key) {
    return new CommandRequest(new IdempotencyKey(key), incoming.hash(),
        incoming.requestId());
  }

  /** O lote que acabou de nascer: todas as execuções pendentes, sem registro lido. */
  private static RestResponse<BatchResponse> accepted(String workspaceId,
      MigrationBatch batch) {
    List<ItemResponse> items = batch.runs().stream()
        .map(run -> new ItemResponse(
            run.value(), MigrationBatch.BatchItemStatus.PENDING.name(), null,
            null))
        .toList();
    int total = batch.runs().size();
    BatchResponse body = new BatchResponse(batch.id().value(),
        batch.plan().value(), batch.analysis().value(), batch.cancelled(),
        items,
        new ReportResponse(0, 0, 0, total, 0));
    return RestResponse.ResponseBuilder
        .create(RestResponse.Status.ACCEPTED, body)
        .header(MigrationPlansResource.LOCATION, "/v1/workspaces/"
            + workspaceId + "/migration-batches/" + batch.id().value())
        .build();
  }
}
