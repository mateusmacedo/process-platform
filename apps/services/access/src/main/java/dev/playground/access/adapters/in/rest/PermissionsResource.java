package dev.playground.access.adapters.in.rest;

import dev.playground.access.core.access.domain.model.Permission;
import io.quarkus.security.Authenticated;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.List;

@Path("/permissions")
@Authenticated
public class PermissionsResource {

  @GET
  @Produces(MediaType.APPLICATION_JSON)
  public List<String> catalog() {
    return WorkspaceResponse.codes(Permission.all());
  }
}
