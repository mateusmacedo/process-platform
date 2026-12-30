package dev.processplatform.run.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;

import dev.processplatform.rest.errors.ErrorResponse;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.application.service.ListIncidents;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.constraints.NotBlank;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * Os incidentes abertos do workspace (ADR 0043), com a permissão
 * {@code executions:read}, do aberto há mais tempo para o mais novo, na mesma
 * paginação da lista de execuções.
 */
@Tag(name = "Runs Resource")
@Path("/v1/workspaces/{workspaceId}/incidents")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class IncidentsResource {

  private static final String OPEN = "open";
  private static final String UNKNOWN_STATE = "Estado desconhecido. Use"
      + " open.";

  private final ListIncidents listIncidents;

  IncidentsResource(ListIncidents listIncidents) {
    this.listIncidents = listIncidents;
  }

  @APIResponse(responseCode = "200",
      description = "Uma página dos incidentes abertos, do aberto há mais"
          + " tempo para o mais novo",
      content = @Content(
          schema = @Schema(implementation = IncidentsResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Estado desconhecido ou cursor de outra lista",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "500", description = "Erro interno",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  public Uni<IncidentsResponse> list(@RestPath @NotBlank String workspaceId,
      @Parameter(description = "O estado dos incidentes; sem ele, os"
          + " abertos",
          schema = @Schema(enumeration = {OPEN})) @RestQuery String state,
      @Parameter(
          description = "O nextCursor da página anterior") @RestQuery String cursor) {
    return Uni.createFrom().deferred(() -> {
      requireOpen(state);
      return listIncidents.execute(new ListIncidents.Command(
          new WorkspaceId(workspaceId), Queries.given(cursor).orElse(null)));
    }).map(IncidentsResponse::of);
  }

  private static void requireOpen(String state) {
    boolean other = Queries.given(state).filter(given -> !OPEN.equals(given))
        .isPresent();
    if (other) {
      throw RunError.invalidInput(UNKNOWN_STATE);
    }
  }
}
