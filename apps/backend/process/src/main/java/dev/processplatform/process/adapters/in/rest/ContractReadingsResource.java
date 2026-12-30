package dev.processplatform.process.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.extensions.Extension;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.RestPath;

import dev.processplatform.process.core.application.service.ReadContract;
import dev.processplatform.process.core.domain.model.ContractProposal;
import dev.processplatform.process.core.domain.model.ContractReading;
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
 * NOTE: a leitura só calcula: ela lê o arquivo que vem no pedido, não busca
 * nenhum endereço dele e não grava nada; por isso pede a permissão de leitura.
 * Quem grava a proposta é o rascunho.
 */
@APIResponse(responseCode = "400",
    description = "Entrada inválida, ou arquivo que não pode ser importado:"
        + " contract_format_unknown, contract_format_not_supported,"
        + " contract_not_readable, contract_without_operations,"
        + " contract_too_many_operations ou contract_selection_invalid",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão no workspace",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404",
    description = "O processo não existe no workspace",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "413",
    description = "Arquivo maior que o limite: contract_too_large",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/processes/{processId}/contract-readings")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class ContractReadingsResource {

  private static final Logger LOG = Logger
      .getLogger(ContractReadingsResource.class);

  private final ReadContract readContract;

  ContractReadingsResource(ReadContract readContract) {
    this.readContract = readContract;
  }

  @APIResponse(responseCode = "200",
      description = "As operações do arquivo ou, com as escolhidas no pedido, a"
          + " proposta pronta para o documento; nos dois casos, com o que não"
          + " entrou",
      content = @Content(schema = @Schema(
          implementation = ContractReadingResponse.class)))
  @Extension(name = "x-idempotency-exempt",
      value = "Só lê o contrato enviado; não grava nada")
  @POST
  @Consumes(MediaType.APPLICATION_JSON)
  public Uni<ContractReadingResponse> read(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String processId,
      @NotNull @Valid ContractReadingRequest request) {
    ReadContract.Command command = new ReadContract.Command(
        new WorkspaceId(workspaceId), new ProcessId(processId),
        request.file(), request.chosen());
    return readContract.execute(command)
        .invoke(reading -> register(command, reading))
        .map(ContractReadingResponse::of);
  }

  /** NOTE: a chamada que só lista fica com a linha que cada pedido já tem. */
  private static void register(ReadContract.Command command,
      ContractReading reading) {
    if (reading instanceof ContractProposal proposal) {
      registerProposal(command, proposal);
    }
  }

  /** WHY: nada do arquivo vai ao log, nem o nome dele: só as contagens. */
  private static void registerProposal(ReadContract.Command command,
      ContractProposal proposal) {
    ContractProposal.Counts counts = proposal.counts();
    LOG.infof("Contrato de serviço lido: workspaceId=%s processId=%s format=%s"
        + " operations=%d chosen=%d notices=%d externalReferences=%d",
        command.workspace().value(), command.process().value(),
        proposal.source().format(), counts.operations(), counts.chosen(),
        proposal.notices().size(), counts.externalReferences());
  }
}
