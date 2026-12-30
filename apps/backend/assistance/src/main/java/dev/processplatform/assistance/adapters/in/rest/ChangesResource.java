package dev.processplatform.assistance.adapters.in.rest;

import java.util.Optional;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.Produces;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;

import dev.processplatform.assistance.core.application.service.ListSuggestionChanges;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;

/** O fluxo de mudanças que o painel e o tempo real consultam. */
@Path("/v1/workspaces/{workspaceId}/changes")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
public class ChangesResource {

  private final ListSuggestionChanges listSuggestionChanges;

  ChangesResource(ListSuggestionChanges listSuggestionChanges) {
    this.listSuggestionChanges = listSuggestionChanges;
  }

  @APIResponse(responseCode = "200",
      description = "As mudanças depois do cursor",
      content = @Content(
          schema = @Schema(implementation = ChangesResponse.class)))
  @APIResponse(responseCode = "400", description = "Cursor inválido",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Não existe no espaço",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "410",
      description = "Cursor mais velho que o registro (changes_cursor_expired)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "503", description = "Autorização indisponível",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão no espaço",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  public Uni<ChangesResponse> list(@RestPath String workspaceId,
      @RestQuery String after) {
    Optional<String> given = Optional.ofNullable(after)
        .filter(text -> !text.isBlank());
    return listSuggestionChanges
        .execute(new ListSuggestionChanges.Command(
            new WorkspaceId(workspaceId), given))
        .map(ChangesResponse::of);
  }
}
