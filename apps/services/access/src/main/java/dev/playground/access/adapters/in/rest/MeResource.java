package dev.playground.access.adapters.in.rest;

import dev.playground.access.core.access.application.service.ListMyWorkspaces;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/me")
@Authenticated
public class MeResource {

  private final Caller caller;
  private final ListMyWorkspaces listMyWorkspaces;

  MeResource(Caller caller, ListMyWorkspaces listMyWorkspaces) {
    this.caller = caller;
    this.listMyWorkspaces = listMyWorkspaces;
  }

  @GET
  @Produces(MediaType.APPLICATION_JSON)
  public Uni<MeResponse> me() {
    boolean platformAdmin = caller.platformAdmin();
    return caller.person()
        .flatMap(person -> listMyWorkspaces.execute(person.id())
            .map(workspaces -> MeResponse.of(person, platformAdmin,
                workspaces)));
  }
}
