package dev.processplatform.process.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;
import org.jboss.resteasy.reactive.RestResponse.ResponseBuilder;

import dev.processplatform.process.core.application.service.ListRevisions;
import dev.processplatform.process.core.application.service.ReadDraft;
import dev.processplatform.process.core.application.service.SaveDraft;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.StoredDraft;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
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

  private final ReadDraft readDraft;
  private final SaveDraft saveDraft;
  private final ListRevisions listRevisions;

  DraftResource(ReadDraft readDraft, SaveDraft saveDraft,
      ListRevisions listRevisions) {
    this.readDraft = readDraft;
    this.saveDraft = saveDraft;
    this.listRevisions = listRevisions;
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
  @PUT
  @Consumes(MediaType.APPLICATION_JSON)
  public Uni<RestResponse<DraftResponse>> save(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId,
      @RestHeader("If-Match") String ifMatch,
      @NotNull @Valid DocumentRequest request) {
    return saveDraft
        .execute(new SaveDraft.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId), IfMatch.draft(ifMatch),
            ProcessDocuments.read(request.document())))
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
      @RestPath @NotBlank String processId) {
    return listRevisions
        .execute(new ListRevisions.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId)))
        .map(RevisionsResponse::of);
  }

  private static RestResponse<DraftResponse> reply(StoredDraft draft) {
    return ResponseBuilder.ok(DraftResponse.of(draft))
        .header(IfMatch.ETAG, IfMatch.toEtag(draft.revision().id())).build();
  }
}
