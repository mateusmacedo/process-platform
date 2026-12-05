package dev.playground.board.adapters.out.rest;

import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import java.util.List;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/**
 * O {@code GET /me} do {@code access}: a pessoa que chama, pelo ID interno, e
 * as permissões dela em cada workspace de que participa. Só os campos que o
 * board usa; o resto da resposta é ignorado.
 */
@RegisterRestClient(configKey = "access")
@Path("/me")
public interface AccessClient {

  @GET
  @Produces(MediaType.APPLICATION_JSON)
  Uni<Me> me(@HeaderParam(HttpHeaders.AUTHORIZATION) String authorization);

  record Me(String id, List<JoinedWorkspace> workspaces) {
  }

  record JoinedWorkspace(String id, List<String> permissions) {
  }
}
