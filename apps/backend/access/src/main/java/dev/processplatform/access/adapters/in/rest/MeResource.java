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

@APIResponse(responseCode = "500", description = "Erro interno",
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
    return caller.person()
        .flatMap(person -> listJoinedWorkspaces
            .execute(new Actor(person.id(), platformAdmin))
            .map(workspaces -> MeResponse.of(person, platformAdmin,
                workspaces)));
  }
}
