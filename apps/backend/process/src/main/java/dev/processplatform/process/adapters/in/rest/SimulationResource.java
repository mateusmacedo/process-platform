package dev.processplatform.process.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.extensions.Extension;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestPath;

import dev.processplatform.process.core.application.service.SimulateProcess;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * NOTE: a simulação roda o desenho que vem no pedido e não grava nada; só
 * pede a permissão de leitura. A resposta recusada e o desenho que não
 * começa voltam como {@code 200}, com o problema na lista {@code issues}.
 */
@APIResponse(responseCode = "400",
    description = "Entrada inválida: corpo, parâmetro ou cabeçalho",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão no workspace",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/processes/{processId}/simulations")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class SimulationResource {

  private final SimulateProcess simulateProcess;

  SimulationResource(SimulateProcess simulateProcess) {
    this.simulateProcess = simulateProcess;
  }

  @APIResponse(responseCode = "200",
      description = "A trilha da simulação, a próxima etapa aberta e os"
          + " problemas",
      content = @Content(
          schema = @Schema(implementation = SimulationResponse.class)))
  @APIResponse(responseCode = "404",
      description = "O processo não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @Extension(name = "x-idempotency-exempt",
      value = "Só simula o documento enviado; não grava nada")
  @POST
  @Consumes(MediaType.APPLICATION_JSON)
  public Uni<SimulationResponse> simulate(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId,
      @NotNull @Valid SimulationRequest request) {
    return simulateProcess
        .execute(new SimulateProcess.Command(new WorkspaceId(workspaceId),
            new ProcessId(processId),
            ProcessDocuments.read(request.document()),
            SimulationReader.input(request.input()),
            SimulationReader.answers(request.answers()),
            SimulationReader.start(request.start())))
        .map(SimulationResponse::of);
  }
}
