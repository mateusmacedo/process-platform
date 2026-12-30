package dev.processplatform.run.adapters.in.rest;

import java.util.Optional;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;

import dev.processplatform.rest.errors.ErrorResponse;
import dev.processplatform.run.core.application.service.ListRuns;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.constraints.NotBlank;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * As execuções de um cartão, da mais antiga para a mais nova, com a
 * permissão {@code executions:read}. O início manual
 * ({@code POST} nesta rota) é do {@code board} (ADR 0040).
 */
@APIResponse(responseCode = "400", description = "Cursor de outra lista",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Tag(name = "Runs Resource")
@Path("/v1/workspaces/{workspaceId}/cards/{cardId}/runs")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class CardRunsResource {

  private final ListRuns listRuns;

  CardRunsResource(ListRuns listRuns) {
    this.listRuns = listRuns;
  }

  @APIResponse(responseCode = "200",
      description = "Uma página das execuções do cartão, da iniciada há mais"
          + " tempo para a mais nova",
      content = @Content(schema = @Schema(implementation = RunsResponse.class)))
  @GET
  public Uni<RunsResponse> list(@RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @Parameter(
          description = "O nextCursor da página anterior") @RestQuery String cursor) {
    return listRuns
        .execute(new ListRuns.Command(new WorkspaceId(workspaceId),
            Optional.empty(), Optional.of(new CardId(cardId)),
            Queries.given(cursor).orElse(null)))
        .map(RunsResponse::of);
  }
}
