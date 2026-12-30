package dev.processplatform.process.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;
import org.jboss.resteasy.reactive.RestResponse;
import org.jboss.resteasy.reactive.RestResponse.ResponseBuilder;

import dev.processplatform.process.core.application.service.PageRevisions;
import dev.processplatform.process.core.application.service.ReadDraft;
import dev.processplatform.process.core.application.service.ReadRevision;
import dev.processplatform.process.core.application.service.RestoreRevision;
import dev.processplatform.process.core.application.service.SaveDraft;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.StoredDraft;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * NOTE: o rascunho tem revisões imutáveis (ADR 0039). O {@code ETag} é o id
 * da revisão corrente; o {@code PUT} exige o {@code If-Match} com a revisão
 * lida ({@code 428} sem ele) e responde {@code 412}, com o {@code ETag} da
 * corrente, quando ela já mudou.
 */
@APIResponse(responseCode = "400",
    description = "Entrada inválida: corpo, parâmetro ou cabeçalho",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão no workspace",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/processes/{processId}/draft")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class DraftResource {

  private static final Logger LOG = Logger.getLogger(DraftResource.class);
  private static final int MAX_PAGE_SIZE = 50;

  private final ReadDraft readDraft;
  private final SaveDraft saveDraft;
  private final PageRevisions pageRevisions;
  private final ReadRevision readRevision;
  private final RestoreRevision restoreRevision;

  private final KeyedRequests keyed;

  DraftResource(ReadDraft readDraft, SaveDraft saveDraft,
      PageRevisions pageRevisions, ReadRevision readRevision,
      RestoreRevision restoreRevision, KeyedRequests keyed) {
    this.readDraft = readDraft;
    this.saveDraft = saveDraft;
    this.pageRevisions = pageRevisions;
    this.readRevision = readRevision;
    this.restoreRevision = restoreRevision;
    this.keyed = keyed;
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = IfMatch.ETAG),
      description = "O rascunho corrente, com o id da revisão no ETag",
      content = @Content(
          schema = @Schema(implementation = DraftResponse.class)))
  @APIResponse(responseCode = "404",
      description = "O processo não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  public Uni<RestResponse<DraftResponse>> read(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId) {
    return readDraft
        .execute(new ReadDraft.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId)))
        .map(DraftResource::reply);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = IfMatch.ETAG),
      description = "Revisão gravada, com o id dela no ETag",
      content = @Content(
          schema = @Schema(implementation = DraftResponse.class)))
  @APIResponse(responseCode = "404",
      description = "O processo não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412", headers = @Header(ref = IfMatch.ETAG),
      description = "O rascunho mudou desde a leitura do If-Match; o ETag da"
          + " resposta é o da revisão corrente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "428", description = "Falta o If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409", description = KeyedRequests.REFUSED,
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PUT
  @Consumes(MediaType.APPLICATION_JSON)
  public Uni<RestResponse<DraftResponse>> save(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId,
      @RestHeader("If-Match") String ifMatch,
      @RestHeader(KeyedRequests.HEADER) @NotNull @Pattern(
          regexp = KeyedRequests.FORMAT) String idempotencyKey,
      @NotNull @Valid DocumentRequest request) {
    return saveDraft
        .execute(new SaveDraft.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId), IfMatch.draft(ifMatch),
            ProcessDocuments.read(request.document()),
            keyed.keyFor("saveDraft", idempotencyKey)))
        .map(DraftResource::reply);
  }

  @APIResponse(responseCode = "200",
      description = "O histórico de revisões, da mais nova para a mais antiga",
      content = @Content(
          schema = @Schema(implementation = RevisionsResponse.class)))
  @APIResponse(responseCode = "404",
      description = "O processo não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  @Path("/revisions")
  public Uni<RevisionsResponse> revisions(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId,
      @RestQuery @Min(1) @Max(MAX_PAGE_SIZE) Integer limit,
      @RestQuery String cursor) {
    return pageRevisions
        .execute(new PageRevisions.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId),
            limit == null ? MAX_PAGE_SIZE : limit, cursor))
        .map(RevisionsResponse::of);
  }

  @APIResponse(responseCode = "200", description = "A revisão e o documento",
      content = @Content(
          schema = @Schema(implementation = DraftResponse.class)))
  @APIResponse(responseCode = "404",
      description = "O processo ou a revisão não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  @Path("/revisions/{number}")
  public Uni<DraftResponse> revision(@RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId, @RestPath long number) {
    return readRevision
        .execute(new ReadRevision.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId), number))
        .map(DraftResponse::of);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = IfMatch.ETAG),
      description = "Revisão nova com o documento da antiga",
      content = @Content(
          schema = @Schema(implementation = DraftResponse.class)))
  @APIResponse(responseCode = "404",
      description = "O processo ou a revisão não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409", description = KeyedRequests.REFUSED,
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O rascunho mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "428", description = "Falta o If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Path("/revisions/{number}/restore")
  public Uni<RestResponse<DraftResponse>> restore(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId, @RestPath long number,
      @RestHeader("If-Match") String ifMatch,
      @RestHeader(KeyedRequests.HEADER) @NotNull @Pattern(
          regexp = KeyedRequests.FORMAT) String idempotencyKey) {
    KeyedRequests.Tracked tracked = keyed.tracked("restoreRevision",
        idempotencyKey);
    return restoreRevision
        .execute(new RestoreRevision.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId), number, IfMatch.draft(ifMatch),
            tracked.key()))
        .invoke(draft -> tracked.logUnlessReplayed(() -> LOG.infof(
            "Draft restored workspaceId=%s processId=%s from=%d to=%d",
            workspaceId, processId, number, draft.revision().number())))
        .map(DraftResource::reply);
  }

  private static RestResponse<DraftResponse> reply(StoredDraft draft) {
    return ResponseBuilder.ok(DraftResponse.of(draft))
        .header(IfMatch.ETAG, IfMatch.toEtag(draft.revision().id())).build();
  }
}
