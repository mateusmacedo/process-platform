package dev.processplatform.assistance.adapters.in.rest;

import java.util.Optional;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;

import dev.processplatform.assistance.core.application.service.ExplainPath;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;

/** "Explicar caminho": leitura síncrona, sem modelo, fila nem gasto. */
@Path("/v1/workspaces/{workspaceId}/assistance/explanations")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
public class PathExplanationsResource {

  /** Vazio vale como ausente; o resto segue o formato dos ids do serviço. */
  private static final String IDENTIFIER = "^[^#\\s\\x00-\\x1F\\x7F]{0,128}$";

  private final ExplainPath explainPath;

  PathExplanationsResource(ExplainPath explainPath) {
    this.explainPath = explainPath;
  }

  @APIResponse(responseCode = "200", description = "A explicação do caminho",
      content = @Content(
          schema = @Schema(implementation = PathExplanationResponse.class)))
  @APIResponse(responseCode = "400", description = "Pedido inválido",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Não existe no espaço",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409", description = "Operação desligada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "503",
      description = "Quadro ou autorização indisponível",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  public Uni<PathExplanationResponse> view(@RestPath String workspaceId,
      @RestQuery @NotBlank @Pattern(regexp = IDENTIFIER) String cardId,
      @RestQuery @Pattern(regexp = IDENTIFIER) String runId) {
    PathExplanationLog log = new PathExplanationLog();
    return Uni.createFrom()
        .deferred(() -> explainPath
            .execute(new ExplainPath.Command(new WorkspaceId(workspaceId),
                cardId, Optional.ofNullable(runId)
                    .filter(id -> !id.isBlank()))))
        .invoke(log::explained).onFailure().invoke(log::failed)
        .map(PathExplanationResponse::of);
  }
}
