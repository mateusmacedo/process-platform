package dev.processplatform.access.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;

import dev.processplatform.access.core.application.service.ListJoinedWorkspaces;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@APIResponse(responseCode = "404",
    description = "Primeiro acesso de uma identidade que o provedor não conhece",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "503",
    description = "O provedor de identidade não respondeu no primeiro acesso",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/me")
@Authenticated
public class MeResource {

  private final Caller caller;
  private final ListJoinedWorkspaces listJoinedWorkspaces;

  MeResource(Caller caller, ListJoinedWorkspaces listJoinedWorkspaces) {
    this.caller = caller;
    this.listJoinedWorkspaces = listJoinedWorkspaces;
  }

  @APIResponse(responseCode = "200",
      description = "A pessoa que chama e os workspaces de que ela participa;"
          + " quem administra a plataforma participa de todos",
      content = @Content(schema = @Schema(implementation = MeResponse.class)))
  @GET
  @Produces(MediaType.APPLICATION_JSON)
  public Uni<MeResponse> me() {
    boolean platformAdmin = caller.platformAdmin();
    return caller.refreshedPerson()
        .flatMap(person -> listJoinedWorkspaces
            .execute(new Actor(person.id(), platformAdmin))
            .map(workspaces -> MeResponse.of(person, platformAdmin,
                workspaces)));
  }
}
