package dev.processplatform.access.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestPath;

import dev.processplatform.access.core.application.service.CheckWorkspaceStatus;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.constraints.NotBlank;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * A situação do workspace para os serviços que agem sem pessoa. Só token de
 * máquina a chama ({@link MachineTokenClaims}); ela lê e não muda nada.
 */
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/workspaces/{id}/status")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
public class WorkspaceStatusResource {

  private final MachineCaller machine;
  private final CheckWorkspaceStatus checkWorkspaceStatus;

  WorkspaceStatusResource(MachineCaller machine,
      CheckWorkspaceStatus checkWorkspaceStatus) {
    this.machine = machine;
    this.checkWorkspaceStatus = checkWorkspaceStatus;
  }

  @APIResponse(responseCode = "204", description = "Workspace ativo")
  @APIResponse(responseCode = "403",
      description = "Token de máquina sem o escopo de situação do workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404",
      description = "Workspace excluído ou inexistente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  public Uni<Void> status(@RestPath @NotBlank String id) {
    machine.requireStatusScope();
    return checkWorkspaceStatus.execute(new WorkspaceId(id));
  }
}
