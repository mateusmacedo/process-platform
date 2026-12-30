package dev.processplatform.process.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.extensions.Extension;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;

import dev.processplatform.process.core.application.service.CompareRevisions;
import dev.processplatform.process.core.application.service.ValidateProcess;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * NOTE: a validação e a comparação leem o grafo que vem no pedido ou o que o
 * serviço guarda, e não gravam nada: só pedem a permissão de leitura. A
 * validação responde {@code 200} também para o grafo com problemas.
 */
@APIResponse(responseCode = "400",
    description = "Entrada inválida: corpo, parâmetro ou cabeçalho",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão no workspace",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/processes/{processId}")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class AnalysisResource {

  private final ValidateProcess validateProcess;
  private final CompareRevisions compareRevisions;

  AnalysisResource(ValidateProcess validateProcess,
      CompareRevisions compareRevisions) {
    this.validateProcess = validateProcess;
    this.compareRevisions = compareRevisions;
  }

  @APIResponse(responseCode = "200",
      description = "Os problemas do grafo e os níveis; lista vazia quando"
          + " válido",
      content = @Content(
          schema = @Schema(implementation = ValidationResponse.class)))
  @APIResponse(responseCode = "404",
      description = "O processo não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @Extension(name = "x-idempotency-exempt",
      value = "Só valida o documento enviado; não grava nada")
  @POST
  @Path("/validations")
  @Consumes(MediaType.APPLICATION_JSON)
  public Uni<ValidationResponse> validate(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId,
      @NotNull @Valid DocumentRequest request) {
    return validateProcess
        .execute(new ValidateProcess.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId),
            ProcessDocuments.read(request.document())))
        .map(ValidationResponse::of);
  }

  @APIResponse(responseCode = "200",
      description = "O que mudou entre os dois lados, por nó, ligação e raia",
      content = @Content(
          schema = @Schema(implementation = ComparisonResponse.class)))
  @APIResponse(responseCode = "404",
      description = "O processo não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  @Path("/comparisons")
  public Uni<ComparisonResponse> compare(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId, @RestQuery String from,
      @RestQuery String to) {
    return compareRevisions
        .execute(new CompareRevisions.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId), from, to))
        .map(ComparisonResponse::of);
  }
}
