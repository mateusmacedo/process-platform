package dev.processplatform.board.adapters.in.rest;

import java.util.Optional;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;

import dev.processplatform.board.core.application.service.ListChanges;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.constraints.NotBlank;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * O registro de mudanças do workspace (ADR 0045), com a permissão
 * {@code boards:read}: as mudanças dos quadros, das colunas e dos cartões
 * depois de um cursor, para quem
 * acompanha o workspace (o canal de tempo real do BFF) reler o que mudou. O
 * {@code after} vazio é o mesmo que ausente.
 */
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Tag(name = "Changes Resource")
@Path("/v1/workspaces/{workspaceId}/changes")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class ChangesResource {

  private final ListChanges listChanges;

  ChangesResource(ListChanges listChanges) {
    this.listChanges = listChanges;
  }

  @APIResponse(responseCode = "200",
      description = "Até 100 mudanças depois do cursor, mais velhas que 1 s,"
          + " em ordem, com o cursor da última; sem cursor, nenhuma mudança"
          + " e a posição atual",
      content = @Content(
          schema = @Schema(implementation = ChangesResponse.class)))
  @APIResponse(responseCode = "400", description = "Cursor inválido",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "410",
      description = "Cursor mais velho que os 7 dias do registro"
          + " (changes_cursor_expired)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  public Uni<ChangesResponse> list(@RestPath @NotBlank String workspaceId,
      @Parameter(description = "O cursor da página anterior; sem ele, a"
          + " posição atual") @RestQuery String after) {
    Optional<String> given = Optional.ofNullable(after)
        .filter(text -> !text.isBlank());
    return listChanges
        .execute(
            new ListChanges.Command(new WorkspaceId(workspaceId), given))
        .map(ChangesResponse::of);
  }
}
