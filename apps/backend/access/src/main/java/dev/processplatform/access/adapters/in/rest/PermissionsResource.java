package dev.processplatform.access.adapters.in.rest;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;

import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/permissions")
@Authenticated
public class PermissionsResource {

  @APIResponse(responseCode = "200", description = "Catálogo de permissões",
      content = @Content(schema = @Schema(type = SchemaType.ARRAY,
          implementation = String.class)))
  @GET
  @Produces(MediaType.APPLICATION_JSON)
  public List<String> catalog() {
    return WorkspaceResponse.codes(Permission.all());
  }
}
