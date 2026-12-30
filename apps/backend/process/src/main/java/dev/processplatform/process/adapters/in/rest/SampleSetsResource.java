package dev.processplatform.process.adapters.in.rest;

import java.nio.charset.StandardCharsets;
import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;
import org.jboss.resteasy.reactive.RestResponse.ResponseBuilder;
import dev.processplatform.process.core.application.service.CreateSampleSet;
import dev.processplatform.process.core.application.service.ListSampleSets;
import dev.processplatform.process.core.application.service.ReadSampleSet;
import dev.processplatform.process.core.application.service.RemoveSampleSet;
import dev.processplatform.process.core.application.service.ReplaceSampleSet;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.SampleData;
import dev.processplatform.process.core.domain.model.SampleSet;
import dev.processplatform.process.core.domain.model.SampleSetId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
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
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * NOTE: os conjuntos podem ter dado pessoal; por isso também a leitura pede a
 * permissão de edição, a lista não traz os valores e nenhuma linha de log
 * repete o nome ou o conteúdo.
 */
@APIResponse(responseCode = "400",
    description = "Entrada inválida: corpo, parâmetro ou cabeçalho",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão no workspace",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/processes/{processId}/sample-sets")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class SampleSetsResource {

  private static final Logger LOG = Logger
      .getLogger(SampleSetsResource.class);

  private final ListSampleSets listSampleSets;
  private final ReadSampleSet readSampleSet;
  private final CreateSampleSet createSampleSet;
  private final ReplaceSampleSet replaceSampleSet;
  private final RemoveSampleSet removeSampleSet;
  private final KeyedRequests keyed;

  SampleSetsResource(ListSampleSets listSampleSets,
      ReadSampleSet readSampleSet, CreateSampleSet createSampleSet,
      ReplaceSampleSet replaceSampleSet, RemoveSampleSet removeSampleSet,
      KeyedRequests keyed) {
    this.listSampleSets = listSampleSets;
    this.readSampleSet = readSampleSet;
    this.createSampleSet = createSampleSet;
    this.replaceSampleSet = replaceSampleSet;
    this.removeSampleSet = removeSampleSet;
    this.keyed = keyed;
  }

  @APIResponse(responseCode = "200",
      description = "Os conjuntos, sem os valores",
      content = @Content(
          schema = @Schema(implementation = SampleSetsResponse.class)))
  @APIResponse(responseCode = "404",
      description = "O processo não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  public Uni<SampleSetsResponse> list(@RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId) {
    return listSampleSets
        .execute(new ListSampleSets.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId)))
        .map(SampleSetsResponse::of);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = IfMatch.ETAG),
      description = "O conjunto, com a revisão no ETag",
      content = @Content(
          schema = @Schema(implementation = SampleSetContentResponse.class)))
  @APIResponse(responseCode = "404",
      description = "O processo ou o conjunto não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  @Path("/{sampleSetId}")
  public Uni<RestResponse<SampleSetContentResponse>> read(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId,
      @RestPath @NotBlank String sampleSetId) {
    return readSampleSet
        .execute(new ReadSampleSet.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId), new SampleSetId(sampleSetId)))
        .map(stored -> ResponseBuilder.ok(SampleSetContentResponse.of(stored))
            .header(IfMatch.ETAG, IfMatch.toEtag(stored.set().revision()))
            .build());
  }

  @APIResponse(responseCode = "201", headers = @Header(ref = IfMatch.ETAG),
      description = "Conjunto guardado, com a revisão no ETag",
      content = @Content(
          schema = @Schema(implementation = SampleSetResponse.class)))
  @APIResponse(responseCode = "404",
      description = "O processo não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Nome repetido (sample_set_name_taken), máximo atingido"
          + " (sample_set_limit_reached) ou: " + KeyedRequests.REFUSED,
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "413",
      description = "O conjunto passa de 64 KiB (sample_set_too_large)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Consumes(MediaType.APPLICATION_JSON)
  public Uni<RestResponse<SampleSetResponse>> create(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId,
      @RestHeader(KeyedRequests.HEADER) @NotNull @Pattern(
          regexp = KeyedRequests.FORMAT) String idempotencyKey,
      @NotNull @Valid SampleSetRequest request) {
    KeyedRequests.Tracked tracked = keyed.tracked("createSampleSet",
        idempotencyKey);
    SampleData data = SampleSetReader.data(request);
    return createSampleSet
        .execute(new CreateSampleSet.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId), data, tracked.key()))
        .invoke(set -> tracked.logUnlessReplayed(() -> logSaved(set, data)))
        .map(set -> ResponseBuilder
            .create(RestResponse.Status.CREATED, SampleSetResponse.of(set))
            .header(IfMatch.ETAG, IfMatch.toEtag(set.revision())).build());
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = IfMatch.ETAG),
      description = "Conjunto trocado, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = SampleSetResponse.class)))
  @APIResponse(responseCode = "404",
      description = "O processo ou o conjunto não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Nome repetido (sample_set_name_taken), máximo atingido"
          + " (sample_set_limit_reached) ou: " + KeyedRequests.REFUSED,
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O conjunto mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "413",
      description = "O conjunto passa de 64 KiB (sample_set_too_large)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "428", description = "Falta o If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PUT
  @Path("/{sampleSetId}")
  @Consumes(MediaType.APPLICATION_JSON)
  public Uni<RestResponse<SampleSetResponse>> replace(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId,
      @RestPath @NotBlank String sampleSetId,
      @RestHeader("If-Match") String ifMatch,
      @RestHeader(KeyedRequests.HEADER) @NotNull @Pattern(
          regexp = KeyedRequests.FORMAT) String idempotencyKey,
      @NotNull @Valid SampleSetRequest request) {
    long expected = IfMatch.sampleSet(ifMatch);
    KeyedRequests.Tracked tracked = keyed.tracked("replaceSampleSet",
        idempotencyKey);
    SampleData data = SampleSetReader.data(request);
    return replaceSampleSet
        .execute(new ReplaceSampleSet.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId), new SampleSetId(sampleSetId), expected,
            data, tracked.key()))
        .invoke(set -> tracked.logUnlessReplayed(() -> logSaved(set, data)))
        .map(set -> ResponseBuilder.ok(SampleSetResponse.of(set))
            .header(IfMatch.ETAG, IfMatch.toEtag(set.revision())).build());
  }

  @APIResponse(responseCode = "204", description = "Conjunto excluído")
  @APIResponse(responseCode = "404",
      description = "O processo ou o conjunto não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409", description = KeyedRequests.REFUSED,
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O conjunto mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "428", description = "Falta o If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @DELETE
  @Path("/{sampleSetId}")
  public Uni<RestResponse<Void>> remove(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId,
      @RestPath @NotBlank String sampleSetId,
      @RestHeader("If-Match") String ifMatch,
      @RestHeader(KeyedRequests.HEADER) @NotNull @Pattern(
          regexp = KeyedRequests.FORMAT) String idempotencyKey) {
    long expected = IfMatch.sampleSet(ifMatch);
    KeyedRequests.Tracked tracked = keyed.tracked("removeSampleSet",
        idempotencyKey);
    return removeSampleSet
        .execute(new RemoveSampleSet.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId), new SampleSetId(sampleSetId), expected,
            tracked.key()))
        .invoke(() -> tracked.logUnlessReplayed(() -> LOG.infof(
            "Sample set removed workspaceId=%s processId=%s sampleSetId=%s",
            workspaceId, processId, sampleSetId)))
        .map(done -> ResponseBuilder.<Void>noContent().build());
  }

  private static void logSaved(SampleSet set, SampleData data) {
    LOG.infof(
        "Sample set saved workspaceId=%s processId=%s sampleSetId=%s bytes=%d",
        set.workspace().value(), set.process().value(), set.id().value(),
        data.content().getBytes(StandardCharsets.UTF_8).length);
  }
}
