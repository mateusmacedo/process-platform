package dev.processplatform.access.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.extensions.Extension;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestPath;

import dev.processplatform.access.core.application.service.ResolveDirectory;
import dev.processplatform.access.core.domain.model.WorkspaceId;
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
 * A consulta ao diretório que o motor faz ao abrir uma tarefa cujo candidato
 * sai de uma expressão. Só o token de máquina do {@code run} a chama
 * ({@link MachineTokenClaims}); ela lê e não muda nada.
 *
 * <p>
 * WHY: é um {@code POST} porque o e-mail da pessoa vai no corpo: no caminho,
 * ele sairia no trace e no log do gateway.
 */
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/workspaces/{id}/directory-resolutions")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class DirectoryResolutionsResource {

  private final MachineCaller machine;
  private final ResolveDirectory resolveDirectory;

  DirectoryResolutionsResource(MachineCaller machine,
      ResolveDirectory resolveDirectory) {
    this.machine = machine;
    this.resolveDirectory = resolveDirectory;
  }

  @APIResponse(responseCode = "200",
      description = "Quem as referências apontam no diretório do workspace",
      content = @Content(schema = @Schema(
          implementation = DirectoryResolutionsResponse.class)))
  @APIResponse(responseCode = "400", description = "Entrada inválida",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403",
      description = "Token de máquina sem o escopo de leitura do diretório",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Workspace não encontrado",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @Extension(name = "x-idempotency-exempt",
      value = "Só consulta o diretório; não grava nada")
  @POST
  public Uni<DirectoryResolutionsResponse> resolve(
      @RestPath @NotBlank String id,
      @NotNull @Valid DirectoryResolutionsRequest request) {
    machine.requireDirectoryScope();
    return resolveDirectory
        .execute(new WorkspaceId(id), request.toReferences())
        .map(DirectoryResolutionsResponse::of);
  }
}
