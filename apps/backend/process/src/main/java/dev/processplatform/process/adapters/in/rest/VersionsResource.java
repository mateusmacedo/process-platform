package dev.processplatform.process.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;
import org.jboss.resteasy.reactive.RestResponse.ResponseBuilder;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.application.service.DeactivateVersion;
import dev.processplatform.process.core.application.service.ListVersions;
import dev.processplatform.process.core.application.service.PublishVersion;
import dev.processplatform.process.core.application.service.ReadVersion;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * NOTE: publicar grava a versão imutável do rascunho (ADR 0039). Exige a
 * {@code Idempotency-Key} e o {@code If-Match} com a revisão do rascunho que
 * vira versão ({@code 428} sem ele, {@code 412} com revisão velha);
 * responde {@code 201} com o {@code Location} da versão, {@code 422
 * invalid_graph} com os problemas do grafo e {@code 409
 * revision_already_published} para a revisão que já virou versão.
 */
@APIResponse(responseCode = "400",
    description = "Entrada inválida: corpo, parâmetro ou cabeçalho",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão no workspace",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/processes/{processId}/versions")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class VersionsResource {

  private final PublishVersion publishVersion;
  private final ListVersions listVersions;
  private final ReadVersion readVersion;
  private final DeactivateVersion deactivateVersion;

  private final KeyedRequests keyed;

  VersionsResource(PublishVersion publishVersion, ListVersions listVersions,
      ReadVersion readVersion, DeactivateVersion deactivateVersion,
      KeyedRequests keyed) {
    this.publishVersion = publishVersion;
    this.listVersions = listVersions;
    this.readVersion = readVersion;
    this.deactivateVersion = deactivateVersion;
    this.keyed = keyed;
  }

  @APIResponse(responseCode = "201",
      headers = @Header(ref = ProcessReplies.LOCATION),
      description = "Versão publicada; a repetição da mesma Idempotency-Key"
          + " devolve a mesma versão",
      content = @Content(
          schema = @Schema(implementation = VersionSummaryResponse.class)))
  @APIResponse(responseCode = "404",
      description = "O processo não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "A revisão já virou versão (revision_already_published), ou"
          + " a Idempotency-Key já foi usada em outro pedido"
          + " (idempotency_key_reused)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O rascunho mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "422",
      description = "O grafo tem erros que impedem a publicação"
          + " (invalid_graph); os problemas vêm em error.issues",
      content = @Content(
          schema = @Schema(implementation = InvalidGraphResponse.class)))
  @APIResponse(responseCode = "428", description = "Falta o If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  public Uni<RestResponse<VersionSummaryResponse>> publish(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId,
      @RestHeader(KeyedRequests.HEADER) @NotNull @Pattern(
          regexp = KeyedRequests.FORMAT) String idempotencyKey,
      @RestHeader("If-Match") String ifMatch) {
    KeyedRequests.Tracked tracked = keyed.tracked("publishVersion",
        idempotencyKey);
    return publishVersion
        .execute(new PublishVersion.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId), IfMatch.draft(ifMatch), tracked.key()))
        .onFailure(ProcessError.class)
        .invoke(refused -> PublicationRefusals.record(tracked.route(),
            (ProcessError) refused))
        .map(version -> ResponseBuilder
            .create(RestResponse.Status.CREATED,
                VersionSummaryResponse.of(version))
            .header(ProcessReplies.LOCATION,
                ProcessReplies.processPath(new WorkspaceId(workspaceId),
                    processId) + "/versions/" + version.number())
            .build());
  }

  @APIResponse(responseCode = "200",
      description = "As versões, da mais nova para a mais antiga",
      content = @Content(
          schema = @Schema(implementation = VersionsResponse.class)))
  @APIResponse(responseCode = "404",
      description = "O processo não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  @OpenToMachine
  public Uni<VersionsResponse> list(@RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId) {
    return listVersions
        .execute(new ListVersions.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId)))
        .map(VersionsResponse::of);
  }

  @APIResponse(responseCode = "200",
      description = "A versão, com o grafo exato e o documento do editor da"
          + " revisão de origem",
      content = @Content(
          schema = @Schema(implementation = VersionResponse.class)))
  @APIResponse(responseCode = "404",
      description = "O processo ou a versão não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  @Path("/{number}")
  @OpenToMachine
  public Uni<VersionResponse> read(@RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId,
      @RestPath @Min(1) int number) {
    return readVersion
        .execute(new ReadVersion.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId), number))
        .map(VersionResponse::of);
  }

  @APIResponse(responseCode = "204",
      description = "Versão fora de novos inícios; ela continua legível e a"
          + " repetição não muda nada")
  @APIResponse(responseCode = "404",
      description = "O processo ou a versão não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409", description = KeyedRequests.REFUSED,
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Path("/{number}/deactivation")
  public Uni<RestResponse<Void>> deactivate(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId,
      @RestPath @Min(1) int number,
      @RestHeader(KeyedRequests.HEADER) @NotNull @Pattern(
          regexp = KeyedRequests.FORMAT) String idempotencyKey) {
    return deactivateVersion
        .execute(new DeactivateVersion.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId), number,
            keyed.keyFor("deactivateVersion", idempotencyKey)))
        .map(done -> ResponseBuilder.<Void>noContent().build());
  }
}
