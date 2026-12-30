package dev.processplatform.process.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.process.core.application.service.ArchiveProcess;
import dev.processplatform.process.core.application.service.CreateProcess;
import dev.processplatform.process.core.application.service.DuplicateProcess;
import dev.processplatform.process.core.application.service.EditProcess;
import dev.processplatform.process.core.application.service.ListProcesses;
import dev.processplatform.process.core.application.service.ProcessQueries;
import dev.processplatform.process.core.application.service.ProcessWriteCases;
import dev.processplatform.process.core.application.service.RestoreProcess;
import dev.processplatform.process.core.application.service.ViewProcess;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * NOTE: quem pode ler, criar e alterar processos é decidido pelo núcleo, com
 * as permissões que o {@code access} dá à pessoa no workspace (ADR 0033);
 * processo de outro workspace responde {@code 404}. A mudança da definição
 * exige o {@code If-Match} com a revisão lida ({@code 428} sem ele,
 * {@code 412} com revisão velha). A cópia exige {@code Idempotency-Key}.
 */
@APIResponse(responseCode = "400",
    description = "Entrada inválida: corpo, parâmetro ou cabeçalho",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão no workspace",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/processes")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class ProcessesResource {

  private final ListProcesses listProcesses;
  private final CreateProcess createProcess;
  private final ViewProcess viewProcess;
  private final EditProcess editProcess;
  private final ArchiveProcess archiveProcess;
  private final RestoreProcess restoreProcess;
  private final DuplicateProcess duplicateProcess;

  private final KeyedRequests keyed;

  ProcessesResource(ProcessQueries queries, ProcessWriteCases writes,
      KeyedRequests keyed) {
    this.listProcesses = queries.listProcesses();
    this.viewProcess = queries.viewProcess();
    this.createProcess = writes.createProcess();
    this.editProcess = writes.editProcess();
    this.archiveProcess = writes.archiveProcess();
    this.restoreProcess = writes.restoreProcess();
    this.duplicateProcess = writes.duplicateProcess();
    this.keyed = keyed;
  }

  @APIResponse(responseCode = "200",
      description = "Página dos processos por nome, com o cursor da seguinte",
      content = @Content(
          schema = @Schema(implementation = ProcessesResponse.class)))
  @GET
  public Uni<ProcessesResponse> list(@RestPath @NotBlank String workspaceId,
      @RestQuery @DefaultValue("false") boolean archived,
      @RestQuery String cursor) {
    return listProcesses
        .execute(new ListProcesses.Command(new WorkspaceId(workspaceId),
            archived, cursor))
        .map(ProcessesResponse::of);
  }

  @APIResponse(responseCode = "201", headers = {@Header(ref = IfMatch.ETAG),
      @Header(ref = ProcessReplies.LOCATION)},
      description = "Processo criado com a revisão 1 do rascunho",
      content = @Content(
          schema = @Schema(implementation = ProcessSummaryResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Outro processo do workspace já tem o nome (name_taken)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Consumes(MediaType.APPLICATION_JSON)
  public Uni<RestResponse<ProcessSummaryResponse>> create(
      @RestPath @NotBlank String workspaceId,
      @RestHeader(KeyedRequests.HEADER) @NotNull @Pattern(
          regexp = KeyedRequests.FORMAT) String idempotencyKey,
      @NotNull @Valid CreateProcessRequest request) {
    return createProcess
        .execute(new CreateProcess.Command(new WorkspaceId(workspaceId),
            request.name(), request.description(),
            ProcessDocuments.read(request.document()),
            keyed.keyFor("createProcess", idempotencyKey)))
        .map(ProcessReplies::created);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = IfMatch.ETAG),
      description = "O processo, com a revisão da definição no ETag",
      content = @Content(
          schema = @Schema(implementation = ProcessSummaryResponse.class)))
  @APIResponse(responseCode = "404",
      description = "O processo não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  @Path("/{processId}")
  public Uni<RestResponse<ProcessSummaryResponse>> view(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId) {
    return viewProcess
        .execute(new ViewProcess.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId)))
        .map(ProcessReplies::summary);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = IfMatch.ETAG),
      description = "Processo alterado, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = ProcessSummaryResponse.class)))
  @APIResponse(responseCode = "404",
      description = "O processo não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Outro processo do workspace já tem o nome (name_taken)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "A definição mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "428", description = "Falta o If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PATCH
  @Path("/{processId}")
  @Consumes(MediaType.APPLICATION_JSON)
  public Uni<RestResponse<ProcessSummaryResponse>> change(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId,
      @RestHeader("If-Match") String ifMatch,
      @RestHeader(KeyedRequests.HEADER) @NotNull @Pattern(
          regexp = KeyedRequests.FORMAT) String idempotencyKey,
      @NotNull @Valid ChangeProcessRequest request) {
    return editProcess
        .execute(new EditProcess.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId), request.name(), request.description(),
            IfMatch.definition(ifMatch),
            keyed.keyFor("editProcess", idempotencyKey)))
        .map(ProcessReplies::summary);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = IfMatch.ETAG),
      description = "Processo arquivado, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = ProcessSummaryResponse.class)))
  @APIResponse(responseCode = "404",
      description = "O processo não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "A definição mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "428", description = "Falta o If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409", description = KeyedRequests.REFUSED,
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Path("/{processId}/archive")
  public Uni<RestResponse<ProcessSummaryResponse>> archive(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId,
      @RestHeader("If-Match") String ifMatch,
      @RestHeader(KeyedRequests.HEADER) @NotNull @Pattern(
          regexp = KeyedRequests.FORMAT) String idempotencyKey) {
    return archiveProcess
        .execute(new ArchiveProcess.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId), IfMatch.definition(ifMatch),
            keyed.keyFor("archiveProcess", idempotencyKey)))
        .map(ProcessReplies::summary);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = IfMatch.ETAG),
      description = "Processo restaurado, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = ProcessSummaryResponse.class)))
  @APIResponse(responseCode = "404",
      description = "O processo não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "A definição mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "428", description = "Falta o If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409", description = KeyedRequests.REFUSED,
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Path("/{processId}/restore")
  public Uni<RestResponse<ProcessSummaryResponse>> restore(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId,
      @RestHeader("If-Match") String ifMatch,
      @RestHeader(KeyedRequests.HEADER) @NotNull @Pattern(
          regexp = KeyedRequests.FORMAT) String idempotencyKey) {
    return restoreProcess
        .execute(new RestoreProcess.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId), IfMatch.definition(ifMatch),
            keyed.keyFor("restoreProcess", idempotencyKey)))
        .map(ProcessReplies::summary);
  }

  @APIResponse(responseCode = "201", headers = {@Header(ref = IfMatch.ETAG),
      @Header(ref = ProcessReplies.LOCATION)},
      description = "Cópia criada, com o rascunho copiado; a repetição da"
          + " mesma Idempotency-Key devolve a mesma cópia",
      content = @Content(
          schema = @Schema(implementation = ProcessSummaryResponse.class)))
  @APIResponse(responseCode = "404",
      description = "O processo não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "A Idempotency-Key já foi usada em outro pedido"
          + " (idempotency_key_reused), ou o nome da cópia já existe",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Path("/{processId}/duplicates")
  public Uni<RestResponse<ProcessSummaryResponse>> duplicate(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId,
      @RestHeader(KeyedRequests.HEADER) @NotNull @Pattern(
          regexp = KeyedRequests.FORMAT) String idempotencyKey) {
    return duplicateProcess
        .execute(new DuplicateProcess.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId),
            keyed.keyFor("duplicateProcess", idempotencyKey)))
        .map(ProcessReplies::created);
  }
}
